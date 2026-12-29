package com.codingjudge.service;

import com.codingjudge.model.dto.response.AdminProblemSummary;
import com.codingjudge.model.dto.response.ImportPackResponse;
import com.codingjudge.model.dto.response.ImportedProblemSummary;
import com.codingjudge.model.dto.response.PresenceResponse;
import com.codingjudge.model.entity.Problem;
import com.codingjudge.model.entity.TestCase;
import com.codingjudge.model.enums.Difficulty;
import com.codingjudge.model.enums.SubmissionStatus;
import com.codingjudge.repository.ProblemRepository;
import com.codingjudge.repository.SubmissionRepository;
import com.codingjudge.repository.TestCaseRepository;
import com.codingjudge.repository.UserRepository;
import com.codingjudge.template.FunctionSpec;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.util.HtmlUtils;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

@Service
public class AdminService {

    /** A heartbeat newer than this counts the user as online. */
    static final long ACTIVE_WINDOW_MINUTES = 5;

    private final ProblemRepository problemRepository;
    private final TestCaseRepository testCaseRepository;
    private final UserRepository userRepository;
    private final SubmissionRepository submissionRepository;

    public AdminService(ProblemRepository problemRepository,
                        TestCaseRepository testCaseRepository,
                        UserRepository userRepository,
                        SubmissionRepository submissionRepository) {
        this.problemRepository = problemRepository;
        this.testCaseRepository = testCaseRepository;
        this.userRepository = userRepository;
        this.submissionRepository = submissionRepository;
    }

    @PersistenceContext
    private EntityManager entityManager;

    @Transactional(readOnly = true)
    public List<AdminProblemSummary> listProblems() {        List<Problem> problems = problemRepository.findAll();
        List<AdminProblemSummary> result = new ArrayList<>();
        for (Problem problem : problems) {
            int total = (int) testCaseRepository.countByProblemId(problem.getId());
            int samples = (int) testCaseRepository
                    .countByProblemIdAndSampleTrue(problem.getId());
            result.add(AdminProblemSummary.from(problem, total, samples));
        }
        result.sort(Comparator.comparing(AdminProblemSummary::getId));
        return result;
    }

    /**
     * Live traffic snapshot for the admin panel. Five cheap indexed counts,
     * no personal data — safe to poll every ~30s from one professor tab.
     */
    @Transactional(readOnly = true)
    public PresenceResponse getPresence() {
        Instant now = Instant.now();
        long active = userRepository.countByLastSeenAtAfter(
                now.minusSeconds(ACTIVE_WINDOW_MINUTES * 60));
        long registered = userRepository.count();
        long judging = submissionRepository.countByStatus(SubmissionStatus.JUDGING);
        long pending = submissionRepository.countByStatus(SubmissionStatus.PENDING);
        long signupsToday = userRepository.countByCreatedAtAfter(
                LocalDate.now(ZoneOffset.UTC).atStartOfDay().toInstant(ZoneOffset.UTC));
        return new PresenceResponse(active, registered, judging, pending, signupsToday);
    }

    /**
     * Imports a whole contest pack ZIP shared by a professor.
     *
     * Expected layout (one folder per problem, nesting root is ignored):
     * <pre>
     * pack-root/
     *   A-notes-chain/
     *     statement.html
     *     function.json          (optional: enables function-only mode)
     *     tests/sample/*.in + *.ans
     *     tests/secret/*.in + *.ans
     *   B-power-cut/
     *     ...
     * </pre>
     * Problems whose slug already exists are skipped and reported, except that
     * a function.json is still applied so older problems can gain function mode.
     *
     * Memory stays bounded no matter how large the pack is: the upload is
     * spooled to a temp file and every test file is streamed straight into
     * its own row, so at most one .in/.ans pair is ever held in memory.
     */
    @Transactional
    public ImportPackResponse importProblemPack(MultipartFile file, String weekLabel,
                                                Integer defaultTimeLimitMs, Integer defaultMemoryLimitMb,
                                                String defaultDifficulty) {
        if (!StringUtils.hasText(weekLabel)) {
            throw new IllegalArgumentException("Week label is required");
        }
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file is empty");
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase().endsWith(".zip")) {
            throw new IllegalArgumentException("Only ZIP files are supported");
        }

        int timeLimitMs = defaultTimeLimitMs != null ? defaultTimeLimitMs : 2000;
        int memoryLimitMb = defaultMemoryLimitMb != null ? defaultMemoryLimitMb : 256;
        Difficulty fallbackDifficulty = parseDifficultyLenient(defaultDifficulty);

        Path tempZip = spoolUploadToTempFile(file);
        try (ZipFile zip = openZip(tempZip)) {
            List<String> entryNames = listEntryNames(zip);
            Map<String, String> statements = new TreeMap<>();
            for (String name : entryNames) {
                if (name.toLowerCase().endsWith("/statement.html")
                        || name.equalsIgnoreCase("statement.html")) {
                    int slash = name.lastIndexOf('/');
                    String folder = slash >= 0 ? name.substring(0, slash) : "";
                    statements.put(folder, readEntryText(zip, name));
                }
            }
            if (statements.isEmpty()) {
                throw new IllegalArgumentException(
                        "No problem folders found: expected <problem>/statement.html inside the ZIP");
            }

            List<ImportedProblemSummary> results = new ArrayList<>();
            for (Map.Entry<String, String> folderEntry : statements.entrySet()) {
                String folder = folderEntry.getKey();
                String baseName = folder.contains("/") ? folder.substring(folder.lastIndexOf('/') + 1) : folder;
                String slug = sanitizeSlug(baseName);

                String functionSpec = readFunctionSpec(zip, folder);

                Optional<Problem> existing = problemRepository.findBySlug(slug);
                if (existing.isPresent()) {
                    if (functionSpec != null) {
                        existing.get().setFunctionSpec(functionSpec);
                        problemRepository.save(existing.get());
                    }
                    results.add(new ImportedProblemSummary(slug, baseName, "SKIPPED", 0, 0,
                            functionSpec == null ? "Problem already exists"
                                    : "Problem already exists; function template updated"));
                    continue;
                }

                ParsedStatement parsed = parseStatementHtml(folderEntry.getValue());
                String title = StringUtils.hasText(parsed.title) ? parsed.title : baseName;

                Problem problem = new Problem();
                problem.setSlug(slug);
                problem.setTitle(title);
                problem.setStatement(StringUtils.hasText(parsed.story) ? parsed.story : title);
                problem.setInputFormat(StringUtils.hasText(parsed.inputFormat) ? parsed.inputFormat : "-");
                problem.setOutputFormat(StringUtils.hasText(parsed.outputFormat) ? parsed.outputFormat : "-");
                problem.setConstraints(null);
                problem.setDifficulty(parsed.difficulty != null ? parsed.difficulty : fallbackDifficulty);
                problem.setWeekLabel(weekLabel.trim());
                problem.setTimeLimitMs(parsed.timeLimitMs != null ? parsed.timeLimitMs : timeLimitMs);
                problem.setMemoryLimitMb(memoryLimitMb);
                problem.setFunctionSpec(functionSpec);
                Problem saved = problemRepository.save(problem);

                Map<String, String[]> sampleFiles = collectTestEntryNames(entryNames, folder, "sample");
                Map<String, String[]> secretFiles = collectTestEntryNames(entryNames, folder, "secret");

                int order = 0;
                int sampleCount = 0;
                for (Map.Entry<String, String[]> test : sampleFiles.entrySet()) {
                    TestCase tc = new TestCase();
                    tc.setProblem(saved);
                    tc.setInputData(readEntryText(zip, test.getValue()[0]));
                    tc.setExpectedOutput(readEntryText(zip, test.getValue()[1]));
                    tc.setSample(true);
                    tc.setSortOrder(order++);
                    testCaseRepository.save(tc);
                    sampleCount++;
                    // Flush every row: test files range from bytes to megabytes,
                    // so a row-count batch would still let one big problem
                    // accumulate tens of MB in the session and OOM the heap.
                    saved = flushImportBatch(saved);
                }
                int hiddenCount = 0;
                for (Map.Entry<String, String[]> test : secretFiles.entrySet()) {
                    TestCase tc = new TestCase();
                    tc.setProblem(saved);
                    tc.setInputData(readEntryText(zip, test.getValue()[0]));
                    tc.setExpectedOutput(readEntryText(zip, test.getValue()[1]));
                    tc.setSample(false);
                    tc.setSortOrder(order++);
                    testCaseRepository.save(tc);
                    hiddenCount++;
                    saved = flushImportBatch(saved);
                }

                results.add(new ImportedProblemSummary(slug, title, "CREATED",
                        sampleCount, hiddenCount,
                        sampleCount + hiddenCount == 0 ? "No .in/.ans pairs found" : "Imported successfully"));
            }

            return new ImportPackResponse(results);
        } catch (IOException e) {
            throw new IllegalArgumentException("Failed to read ZIP file: " + e.getMessage());
        } finally {
            try {
                Files.deleteIfExists(tempZip);
            } catch (IOException ignored) {
            }
        }
    }

    /** Returns the folder's validated function.json, or null when it has none. */
    private String readFunctionSpec(ZipFile zip, String folder) throws IOException {
        String entryName = folder.isEmpty() ? "function.json" : folder + "/function.json";
        if (zip.getEntry(entryName) == null) {
            return null;
        }
        String json = readEntryText(zip, entryName);
        try {
            FunctionSpec.parse(json);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(entryName + ": " + e.getMessage());
        }
        return json;
    }

    /**
     * Flushes pending test-case inserts and clears the session so a huge
     * pack never accumulates in memory. Returns a managed Problem reference
     * for the rows still to come.
     */
    private Problem flushImportBatch(Problem problem) {
        entityManager.flush();
        entityManager.clear();
        return problemRepository.getReferenceById(problem.getId());
    }

    private Path spoolUploadToTempFile(MultipartFile file) {
        try {
            Path temp = Files.createTempFile("problem-pack-", ".zip");
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, temp, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                }
                throw new IllegalArgumentException("Failed to read ZIP file: " + e.getMessage());
            }
            return temp;
        } catch (IOException e) {
            throw new IllegalArgumentException("Failed to read ZIP file: " + e.getMessage());
        }
    }

    private ZipFile openZip(Path tempZip) throws IOException {
        return new ZipFile(tempZip.toFile(), StandardCharsets.UTF_8);
    }

    private List<String> listEntryNames(ZipFile zip) {
        List<String> names = new ArrayList<>();
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            if (!entry.isDirectory()) {
                names.add(entry.getName());
            }
        }
        return names;
    }

    private String readEntryText(ZipFile zip, String entryName) throws IOException {
        ZipEntry entry = zip.getEntry(entryName);
        if (entry == null || entry.isDirectory()) {
            throw new IOException("Missing ZIP entry: " + entryName);
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8))) {
            String line;
            boolean first = true;
            while ((line = reader.readLine()) != null) {
                if (!first) {
                    sb.append("\n");
                }
                sb.append(line);
                first = false;
            }
        }
        return sb.toString();
    }

    /**
     * Pairs .in/.ans entry names (not contents, so giant test files never
     * sit in memory together). Ordering and case-insensitive matching are
     * identical to the old content-based version.
     */
    private Map<String, String[]> collectTestEntryNames(List<String> entryNames, String folder, String kind) {
        String prefix = folder.isEmpty() ? "" : folder + "/";
        Map<String, String> inputs = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Map<String, String> outputs = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String name : entryNames) {
            if (!name.startsWith(prefix)) {
                continue;
            }
            String relative = name.substring(prefix.length());
            if (!relative.startsWith("tests/" + kind + "/")) {
                continue;
            }
            String fileName = relative.substring(("tests/" + kind + "/").length());
            if (fileName.contains("/")) {
                continue;
            }
            String lower = fileName.toLowerCase();
            if (lower.endsWith(".in")) {
                inputs.put(fileName.substring(0, fileName.length() - 3), name);
            } else if (lower.endsWith(".ans")) {
                outputs.put(fileName.substring(0, fileName.length() - 4), name);
            }
        }
        Map<String, String[]> pairs = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Map.Entry<String, String> in : inputs.entrySet()) {
            String ans = findIgnoreCase(outputs, in.getKey());
            if (ans != null) {
                pairs.put(in.getKey(), new String[]{in.getValue(), ans});
            }
        }
        return pairs;
    }

    private String findIgnoreCase(Map<String, String> map, String key) {
        for (Map.Entry<String, String> e : map.entrySet()) {
            if (e.getKey().equalsIgnoreCase(key)) {
                return e.getValue();
            }
        }
        return null;
    }

    private String sanitizeSlug(String raw) {
        String slug = raw == null ? "" : raw.trim().toLowerCase().replaceAll("[^a-z0-9]+", "-");
        slug = slug.replaceAll("^-+|-+$", "");
        if (slug.isEmpty()) {
            slug = "problem";
        }
        if (slug.length() > 100) {
            slug = slug.substring(0, 100).replaceAll("-+$", "");
        }
        return slug;
    }

    private Difficulty parseDifficultyLenient(String difficulty) {
        if (!StringUtils.hasText(difficulty)) {
            return Difficulty.MEDIUM;
        }
        try {
            return Difficulty.valueOf(difficulty.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return Difficulty.MEDIUM;
        }
    }

    private static final Pattern PRE_BLOCK =
            Pattern.compile("<pre[^>]*>.*?</pre>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern SUPERSCRIPT =
            Pattern.compile("<sup[^>]*>(.*?)</sup>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern SUBSCRIPT =
            Pattern.compile("<sub[^>]*>(.*?)</sub>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private static class ParsedStatement {
        String title;
        String story;
        String inputFormat;
        String outputFormat;
        Difficulty difficulty;
        Integer timeLimitMs;
    }

    private ParsedStatement parseStatementHtml(String html) {
        ParsedStatement parsed = new ParsedStatement();
        if (html == null) {
            return parsed;
        }
        parsed.title = extractTag(html, "h1");
        String meta = extractFirst(html, "<p\\s+class=\"meta\"[^>]*>(.*?)</p>");
        if (meta != null) {
            String metaText = stripTags(meta).toLowerCase();
            Matcher diff = Pattern.compile("difficulty:\\s*([^.]+)").matcher(metaText);
            if (diff.find()) {
                String level = diff.group(1).trim();
                if (level.contains("very easy") || level.equals("easy")) {
                    parsed.difficulty = Difficulty.EASY;
                } else if (level.contains("medium")) {
                    parsed.difficulty = Difficulty.MEDIUM;
                } else if (level.contains("hard")) {
                    parsed.difficulty = Difficulty.HARD;
                }
            }
            Matcher time = Pattern.compile("time limit:\\s*([\\d.]+)\\s*seconds?").matcher(metaText);
            if (time.find()) {
                try {
                    parsed.timeLimitMs = (int) (Double.parseDouble(time.group(1)) * 1000);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        String headerEnd = "</header>";
        int bodyStart = html.toLowerCase().indexOf(headerEnd);
        String afterHeader = bodyStart >= 0 ? html.substring(bodyStart + headerEnd.length()) : html;
        String inputHeading = findHeading(afterHeader, "input");
        String outputHeading = findHeading(afterHeader, "output");
        String examplesHeading = findHeading(afterHeader, "examples");
        if (inputHeading != null) {
            parsed.story = paragraphsToText(afterHeader.substring(0, afterHeader.indexOf(inputHeading)));
            if (outputHeading != null) {
                parsed.inputFormat = paragraphsToText(
                        afterHeader.substring(afterHeader.indexOf(inputHeading) + inputHeading.length(),
                                afterHeader.indexOf(outputHeading)));
                if (examplesHeading != null) {
                    parsed.outputFormat = paragraphsToText(
                            afterHeader.substring(afterHeader.indexOf(outputHeading) + outputHeading.length(),
                                    afterHeader.indexOf(examplesHeading)));
                } else {
                    parsed.outputFormat = paragraphsToText(
                            afterHeader.substring(afterHeader.indexOf(outputHeading) + outputHeading.length()));
                }
            }
        } else {
            parsed.story = paragraphsToText(afterHeader);
        }
        return parsed;
    }

    private String findHeading(String html, String name) {
        Matcher m = Pattern.compile("<h2[^>]*>\\s*" + name + "\\s*</h2>",
                Pattern.CASE_INSENSITIVE).matcher(html);
        return m.find() ? m.group(0) : null;
    }

    private String extractTag(String html, String tag) {
        Matcher m = Pattern.compile("<" + tag + "[^>]*>(.*?)</" + tag + ">",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(html);
        return m.find() ? stripTags(m.group(1)).trim() : null;
    }

    private String extractFirst(String html, String regex) {
        Matcher m = Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(html);
        return m.find() ? m.group(1) : null;
    }

    /**
     * Turns statement HTML into the plain text the problem page shows. Line
     * breaks come from the markup, not from how the source file was wrapped.
     */
    private String paragraphsToText(String htmlFragment) {
        if (htmlFragment == null) {
            return "";
        }
        String text = PRE_BLOCK.matcher(htmlFragment)
                .replaceAll(m -> Matcher.quoteReplacement(m.group().replaceAll("\\r?\\n", "<br>")));
        text = text.replaceAll("\\s+", " ")
                .replaceAll("(?i)</t[dh]\\s*>\\s*(?=<t[dh])", " | ")
                .replaceAll("(?i)<br\\s*/?>|</(li|tr)\\s*>", "\n")
                .replaceAll("(?i)</?(p|h[1-6]|ul|ol|table|pre|div)(\\s[^>]*)?>", "\n\n");
        text = stripTags(text);
        text = text.replaceAll("[ \\t\\x0B\\f\\r]+", " ");
        text = text.replaceAll("\\n ", "\n").replaceAll(" \\n", "\n");
        return text.replaceAll("\\n{3,}", "\n\n").trim();
    }

    private String stripTags(String html) {
        if (html == null) {
            return "";
        }
        // Dropping these tags would turn 10<sup>9</sup> into 109.
        String text = SUPERSCRIPT.matcher(html).replaceAll(m -> Matcher.quoteReplacement(
                raised(m.group(1), "0123456789+-\u2212in", "\u2070\u00b9\u00b2\u00b3\u2074\u2075\u2076\u2077\u2078\u2079\u207a\u207b\u207b\u2071\u207f", "^")));
        text = SUBSCRIPT.matcher(text).replaceAll(m -> Matcher.quoteReplacement(
                raised(m.group(1), "0123456789+-\u2212ijklmn", "\u2080\u2081\u2082\u2083\u2084\u2085\u2086\u2087\u2088\u2089\u208a\u208b\u208b\u1d62\u2c7c\u2096\u2097\u2098\u2099", "_")));
        text = text.replaceAll("<[^>]*>", "");
        return HtmlUtils.htmlUnescape(text).replace('\u00a0', ' ');
    }

    /** Unicode super/subscript when every character has one, else a marker such as {@code 2^(a*b)}. */
    private String raised(String html, String plain, String unicode, String marker) {
        String text = HtmlUtils.htmlUnescape(html.replaceAll("<[^>]*>", "")).replaceAll("\\s+", "");
        StringBuilder converted = new StringBuilder();
        for (char c : text.toCharArray()) {
            int index = plain.indexOf(c);
            if (index < 0) {
                return marker + (text.length() == 1 ? text : "(" + text + ")");
            }
            converted.append(unicode.charAt(index));
        }
        return converted.toString();
    }
}
