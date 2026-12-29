package com.codingjudge.judge;

import com.codingjudge.model.entity.Problem;
import com.codingjudge.repository.TestCaseContent;
import com.codingjudge.repository.TestCaseOutline;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Mirrors CodingJudge problems into DOMjudge (Phase 9 design).
 *
 * <p>DOMjudge judges whole submissions against its own test data, so each
 * CodingJudge problem is imported once as a DOMjudge problem and then
 * referenced by id. Identity is {@code externalid = "codingjudge-<id>-<hash>"}
 * where the hash covers sorted test data + limits: editing a problem yields
 * a new DOMjudge problem instead of silently judging against stale data
 * (re-import appends testcases; old mirrors are left for an admin to prune).
 * Lookup-first makes restarts safe: an existing mirror is reused, never
 * duplicated.
 *
 * <p>Suites reach ~70 MB while production runs in a ~128 MB heap, so nothing
 * here may hold more than one test case at a time: hashing streams into the
 * digest and the package is written to, and uploaded from, a temp file.
 */
public class DomjudgeProblemMirror {

    private static final Logger LOG = LoggerFactory.getLogger(DomjudgeProblemMirror.class);
    private static final int CHUNK_CHARS = 8192;

    private final DomjudgeClient client;
    private final String contest;
    private final TestSuiteSource suites;
    private final Map<Long, Mirrored> cache = new ConcurrentHashMap<>();
    private final Map<Long, Object> locks = new ConcurrentHashMap<>();

    /** What a problem looked like when mirrored, and the id it got. */
    private record Mirrored(Fingerprint fingerprint, String domjudgeId) {
    }

    /** Spots an edited suite without re-reading its text on every submission. */
    private record Fingerprint(Integer timeLimitMs, Integer memoryLimitMb,
                               List<TestCaseOutline> cases) {
    }

    public DomjudgeProblemMirror(DomjudgeClient client, String contest, TestSuiteSource suites) {
        this.client = client;
        this.contest = contest;
        this.suites = suites;
    }

    /**
     * Returns the DOMjudge problem id for OUR problem, importing first if
     * needed. The returned id is stable per problem content. {@code ordered}
     * must come from {@link #orderedCases}.
     *
     * <p>Serialized per problem: concurrent first submissions would otherwise
     * import the same package twice, and the second import is rejected.
     */
    public String ensure(Problem problem, List<TestCaseOutline> ordered) {
        Fingerprint fingerprint = new Fingerprint(
                problem.getTimeLimitMs(), problem.getMemoryLimitMb(), ordered);
        synchronized (locks.computeIfAbsent(problem.getId(), id -> new Object())) {
            Mirrored known = cache.get(problem.getId());
            if (known != null && known.fingerprint().equals(fingerprint)) {
                return known.domjudgeId();
            }
            String id = findOrImport(problem, ordered);
            cache.put(problem.getId(), new Mirrored(fingerprint, id));
            return id;
        }
    }

    private String findOrImport(Problem problem, List<TestCaseOutline> ordered) {
        String shortName = "cj-" + problem.getId() + "-" + contentHash(problem, ordered);
        for (DomjudgeClient.ProblemInfo info : client.listProblems(contest)) {
            if (shortName.equals(info.shortName()) || shortName.equals(info.id())) {
                return info.id();
            }
        }
        LOG.info("Importing problem {} as DOMjudge problem {}", problem.getId(), shortName);
        Path packageZip = null;
        try {
            packageZip = Files.createTempFile("domjudge-", ".zip");
            try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(packageZip))) {
                writePackage(problem, ordered, shortName, out);
            }
            return client.importProblem(contest, shortName + ".zip", packageZip);
        } catch (IOException e) {
            throw new DomjudgeClient.DomjudgeException("Failed to build problem package", e);
        } finally {
            deleteQuietly(packageZip);
        }
    }

    /**
     * Short hash over sorted test data + limits: edits change the mirror.
     * The byte sequence is part of every existing mirror's name; changing it
     * would re-import the whole catalogue.
     */
    String contentHash(Problem problem, List<TestCaseOutline> ordered) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            try (Writer out = new OutputStreamWriter(
                    new DigestOutputStream(OutputStream.nullOutputStream(), digest),
                    StandardCharsets.UTF_8)) {
                out.write(problem.getTimeLimitMs() + "|" + problem.getMemoryLimitMb() + "|");
                for (TestCaseOutline outline : ordered) {
                    TestCaseContent content = suites.content(problem, outline.id());
                    writeChunked(out, String.valueOf(content.inputData()));
                    out.write('\0');
                    writeChunked(out, String.valueOf(content.expectedOutput()));
                    out.write('\0');
                    out.write(Boolean.TRUE.equals(outline.sample()) + "\n");
                }
            }
            byte[] hash = digest.digest();
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 4; i++) {
                hex.append(String.format("%02x", hash[i]));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-1 unavailable", e);
        } catch (IOException e) {
            throw new IllegalStateException("Hashing test data failed", e);
        }
    }

    /** Deterministic file order: samples first (by sortOrder), then hidden. */
    List<TestCaseOutline> orderedCases(Problem problem) {
        return suites.outlines(problem).stream()
                .sorted(Comparator
                        .comparing((TestCaseOutline outline) -> !Boolean.TRUE.equals(outline.sample()))
                        .thenComparing(TestCaseOutline::sortOrder,
                                Comparator.nullsLast(Integer::compareTo)))
                .toList();
    }

    /** ICPC-style package DOMjudge imports (proven against 9.0.0 live). */
    void writePackage(Problem problem, List<TestCaseOutline> ordered, String shortName,
                      OutputStream target) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(target)) {
            // Production has ~0.1 CPU: compressing harder costs far more time
            // than uploading the slightly bigger file.
            zip.setLevel(Deflater.BEST_SPEED);
            int sample = 0;
            int secret = 0;
            for (TestCaseOutline outline : ordered) {
                String base = Boolean.TRUE.equals(outline.sample())
                        ? "data/sample/" + ++sample
                        : "data/secret/" + ++secret;
                TestCaseContent content = suites.content(problem, outline.id());
                writeEntry(zip, base + ".in", orEmpty(content.inputData()));
                writeEntry(zip, base + ".ans", orEmpty(content.expectedOutput()));
            }
            String title = problem.getTitle() == null ? shortName : problem.getTitle();
            writeEntry(zip, "problem.yaml", "name: " + title.replace("\n", " ") + "\n");
            int timeLimitSec = problem.getTimeLimitMs() == null
                    ? 2 : Math.max(1, problem.getTimeLimitMs() / 1000);
            writeEntry(zip, "domjudge-problem.ini",
                    "short-name = " + shortName + "\n"
                            + "timelimit = " + timeLimitSec + "\n");
        }
    }

    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }

    private static void writeEntry(ZipOutputStream zip, String name, String content)
            throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        // Flushed, not closed: closing the writer would close the whole ZIP.
        Writer out = new OutputStreamWriter(zip, StandardCharsets.UTF_8);
        writeChunked(out, content);
        out.flush();
        zip.closeEntry();
    }

    /** Writer.write(String) copies its whole argument; feed it small slices. */
    private static void writeChunked(Writer out, String text) throws IOException {
        for (int from = 0; from < text.length(); from += CHUNK_CHARS) {
            out.write(text, from, Math.min(CHUNK_CHARS, text.length() - from));
        }
    }

    private static void deleteQuietly(Path file) {
        if (file == null) {
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            LOG.warn("Could not delete temporary package {}", file, e);
        }
    }
}
