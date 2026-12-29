package com.codingjudge.judge;

import com.codingjudge.model.entity.Problem;
import com.codingjudge.model.entity.TestCase;
import com.codingjudge.model.enums.Difficulty;
import com.codingjudge.repository.TestCaseOutline;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link DomjudgeProblemMirror}: package bytes, stable identity,
 * lookup-before-import and caching. A fake client subclass stands in for HTTP.
 */
class DomjudgeProblemMirrorTest {

    static class FakeClient extends DomjudgeClient {
        final List<DomjudgeClient.ProblemInfo> known = new ArrayList<>();
        final AtomicInteger imports = new AtomicInteger();
        volatile String lastZipFilename;
        volatile Path lastPackage;
        volatile boolean packageExistedDuringUpload;

        FakeClient() {
            super("http://domjudge.invalid", "u", "p");
        }

        @Override
        public List<DomjudgeClient.ProblemInfo> listProblems(String contest) {
            return List.copyOf(known);
        }

        @Override
        public String importProblem(String contest, String zipFilename, Path packageZip) {
            lastPackage = packageZip;
            packageExistedDuringUpload = Files.isRegularFile(packageZip);
            imports.incrementAndGet();
            lastZipFilename = zipFilename;
            return "imported-" + imports.get();
        }
    }

    private Problem problem(long id, int samples, int hidden) {
        Problem problem = new Problem();
        problem.setId(id);
        problem.setSlug("sum-" + id);
        problem.setTitle("Sum " + id);
        problem.setStatement("Add.");
        problem.setInputFormat("Ints.");
        problem.setOutputFormat("Sum.");
        problem.setDifficulty(Difficulty.EASY);
        problem.setWeekLabel("Week 1");
        problem.setTimeLimitMs(2000);
        problem.setMemoryLimitMb(256);
        int order = 0;
        for (int i = 0; i < samples; i++) {
            problem.addTestCase(testCase(100L + i, "3 4", "7", true, order++));
        }
        for (int i = 0; i < hidden; i++) {
            problem.addTestCase(testCase(200L + i, "1 1", "2", false, order++));
        }
        return problem;
    }

    private TestCase testCase(long id, String input, String expected, boolean sample, int order) {
        TestCase testCase = new TestCase();
        testCase.setId(id);
        testCase.setInputData(input);
        testCase.setExpectedOutput(expected);
        testCase.setSample(sample);
        testCase.setSortOrder(order);
        return testCase;
    }

    private static String contentHash(Problem problem) {
        DomjudgeProblemMirror mirror = new DomjudgeProblemMirror(null, "demo", new InMemorySuite());
        return mirror.contentHash(problem, mirror.orderedCases(problem));
    }

    private static String ensure(DomjudgeProblemMirror mirror, Problem problem) {
        return mirror.ensure(problem, mirror.orderedCases(problem));
    }

    @Test
    void contentHashMatchesTheNamesOfExistingMirrors() throws Exception {
        // Mirrors already live in DOMjudge are found by this hash, so its input
        // bytes are frozen. The long cases straddle the chunk boundary with
        // multi-byte characters and a surrogate pair.
        Problem problem = problem(3L, 1, 1);
        String longText = "\u2264".repeat(8191) + "\uD83D\uDE00" + "x".repeat(9000);
        problem.addTestCase(testCase(300L, longText, "a".repeat(20_000), false, 9));
        problem.addTestCase(testCase(301L, "", "0\n", true, 10));

        String canonical = "2000|256|"
                + "3 4\0" + "7\0true\n"
                + "\0" + "0\n\0true\n"
                + "1 1\0" + "2\0false\n"
                + longText + "\0" + "a".repeat(20_000) + "\0false\n";
        byte[] sha = MessageDigest.getInstance("SHA-1")
                .digest(canonical.getBytes(StandardCharsets.UTF_8));
        String expected = String.format("%02x%02x%02x%02x", sha[0], sha[1], sha[2], sha[3]);

        assertThat(contentHash(problem)).isEqualTo(expected);
    }

    @Test
    void repeatSubmissionsDoNotReadTestDataAgain() {
        FakeClient client = new FakeClient();
        InMemorySuite suite = new InMemorySuite();
        DomjudgeProblemMirror mirror = new DomjudgeProblemMirror(client, "demo", suite);
        Problem problem = problem(5L, 1, 2);
        ensure(mirror, problem);
        int reads = suite.contentReads;

        ensure(mirror, problem);

        assertThat(suite.contentReads).isEqualTo(reads);
        assertThat(client.imports.get()).isEqualTo(1);
    }

    @Test
    void editedSuiteOrLimitsAreMirroredAgain() {
        FakeClient client = new FakeClient();
        DomjudgeProblemMirror mirror = new DomjudgeProblemMirror(client, "demo", new InMemorySuite());
        Problem problem = problem(5L, 1, 1);
        ensure(mirror, problem);

        problem.addTestCase(testCase(400L, "9 9", "18", false, 7));
        ensure(mirror, problem);
        problem.setTimeLimitMs(3000);
        ensure(mirror, problem);

        assertThat(client.imports.get()).isEqualTo(3);
    }

    @Test
    void temporaryPackageExistsForUploadAndIsDeletedAfter() {
        FakeClient client = new FakeClient();
        ensure(new DomjudgeProblemMirror(client, "demo", new InMemorySuite()), problem(5L, 1, 1));

        assertThat(client.packageExistedDuringUpload).isTrue();
        assertThat(client.lastPackage).doesNotExist();
    }

    @Test
    void concurrentFirstSubmissionsImportOnce() throws Exception {
        FakeClient client = new FakeClient() {
            @Override
            public String importProblem(String contest, String zipFilename, Path packageZip) {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return super.importProblem(contest, zipFilename, packageZip);
            }
        };
        DomjudgeProblemMirror mirror = new DomjudgeProblemMirror(client, "demo", new InMemorySuite());
        Problem problem = problem(5L, 1, 1);
        Thread first = new Thread(() -> ensure(mirror, problem));
        Thread second = new Thread(() -> ensure(mirror, problem));
        first.start();
        second.start();
        first.join();
        second.join();

        assertThat(client.imports.get()).isEqualTo(1);
    }

    @Test
    void packageContainsSamplesSecretsAndMetadata() throws Exception {
        Problem problem = problem(3L, 1, 2);
        DomjudgeProblemMirror mirror = new DomjudgeProblemMirror(null, "demo", new InMemorySuite());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        mirror.writePackage(problem, mirror.orderedCases(problem), "cj-3-ab12cd34", out);
        byte[] zip = out.toByteArray();

        Set<String> names = new HashSet<>();
        String ini = null;
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                names.add(entry.getName());
                if (entry.getName().equals("domjudge-problem.ini")) {
                    ini = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                }
            }
        }

        assertThat(names).contains(
                "problem.yaml", "domjudge-problem.ini",
                "data/sample/1.in", "data/sample/1.ans",
                "data/secret/1.in", "data/secret/1.ans",
                "data/secret/2.in", "data/secret/2.ans");
        assertThat(ini).contains("short-name = cj-3-ab12cd34").contains("timelimit = 2");
    }

    @Test
    void contentHashChangesWhenTestDataChanges() {
        String before = contentHash(problem(3L, 1, 2));
        Problem edited = problem(3L, 1, 2);
        edited.getTestCases().get(0).setExpectedOutput("8");

        assertThat(contentHash(edited)).isNotEqualTo(before);
    }

    @Test
    void lookupHitSkipsImport() {
        FakeClient client = new FakeClient();
        DomjudgeProblemMirror mirror = new DomjudgeProblemMirror(client, "demo", new InMemorySuite());
        Problem problem = problem(3L, 1, 1);
        ensure(mirror, problem);
        client.known.add(new DomjudgeClient.ProblemInfo("dom-9", "cj-3-" + contentHash(problem), "x"));
        int importsBefore = client.imports.get();

        DomjudgeProblemMirror fresh = new DomjudgeProblemMirror(client, "demo", new InMemorySuite());
        assertThat(ensure(fresh, problem)).isEqualTo("dom-9");
        assertThat(client.imports.get()).isEqualTo(importsBefore);
    }

    @Test
    void secondEnsureHitsCacheWithoutListing() {
        FakeClient client = new FakeClient() {
            int lists;

            @Override
            public List<DomjudgeClient.ProblemInfo> listProblems(String contest) {
                lists++;
                return super.listProblems(contest);
            }
        };
        DomjudgeProblemMirror mirror = new DomjudgeProblemMirror(client, "demo", new InMemorySuite());
        Problem problem = problem(5L, 1, 0);

        String first = ensure(mirror, problem);
        String second = ensure(mirror, problem);

        assertThat(second).isEqualTo(first);
        assertThat(client.imports.get()).isEqualTo(1);
    }

    @Test
    void orderedCasesPutsSamplesFirst() {
        List<TestCaseOutline> ordered = new DomjudgeProblemMirror(null, "demo", new InMemorySuite())
                .orderedCases(problem(9L, 2, 2));

        assertThat(ordered).extracting(TestCaseOutline::sample)
                .containsExactly(true, true, false, false);
    }

    @Test
    void importZipFilenameCarriesShortNameForUniqueExternalId() {
        // DOMjudge derives problem.externalid from the uploaded ZIP filename:
        // a fixed name collides on the second import. The mirror must send
        // the short-name as the filename (verified live).
        FakeClient client = new FakeClient();
        DomjudgeProblemMirror mirror = new DomjudgeProblemMirror(client, "demo", new InMemorySuite());
        Problem problem = problem(3L, 1, 1);

        ensure(mirror, problem);

        String expected = "cj-3-" + contentHash(problem) + ".zip";
        assertThat(client.lastZipFilename).isEqualTo(expected);
    }
}
