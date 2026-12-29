package com.codingjudge.template;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Describes one problem's function signature and how its stdin maps onto the
 * parameters. Authored by professors as {@code function.json} in a problem pack.
 *
 * <p>Everything here ends up inside generated source code, so {@link #validate}
 * only lets through identifiers, known types and quote-free text.
 *
 * @param name      function name the student implements
 * @param returns   int, long, bool, string, int[], long[] or string[]
 * @param input     values in the order they appear in stdin
 * @param multiTest input starts with a test count T, then T cases
 * @param until     cases repeat until the first value equals this sentinel
 * @param trueText  printed for {@code true} (default "true")
 * @param falseText printed for {@code false} (default "false")
 * @param separator how array results are joined: "space" (default) or "newline"
 */
public record FunctionSpec(String name, String returns, List<Input> input, boolean multiTest,
                           String until, String trueText, String falseText, String separator) {

    /**
     * @param type int, long, string (one word), line (whole line, may be blank),
     *             int[], long[], string[], int[][] or long[][]
     * @param size array length: an earlier int input's name, or a number
     * @param pass false for values such as n that are read but not handed to the function
     */
    public record Input(String name, String type, String size, String rows, String cols, Boolean pass) {

        @JsonProperty("pass")
        public Boolean pass() {
            return pass == null || pass;
        }

        boolean isArray() {
            return type.endsWith("[]") && !isGrid();
        }

        boolean isGrid() {
            return type.endsWith("[][]");
        }

        String elementType() {
            return type.replace("[]", "");
        }
    }

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    private static final Set<String> INPUT_TYPES = Set.of("int", "long", "string", "line",
            "int[]", "long[]", "string[]", "int[][]", "long[][]");
    private static final Set<String> RETURN_TYPES = Set.of("int", "long", "bool", "string",
            "int[]", "long[]", "string[]");

    private static final Pattern IDENTIFIER = Pattern.compile("[a-zA-Z][a-zA-Z0-9]{0,39}");
    private static final Pattern NUMBER = Pattern.compile("[1-9][0-9]{0,6}");
    private static final Pattern SAFE_TEXT = Pattern.compile("[A-Za-z0-9 .,_#*+-]{1,40}");

    /** Keywords of the three languages plus every name the generated I/O code itself uses. */
    private static final Set<String> RESERVED = Set.of((
            "abstract and as assert async auto await bool boolean break byte case catch char class const "
            + "continue def default del delete do double elif else enum except explicit export extends "
            + "extern false final finally float for friend from global goto if implements import in inline "
            + "instanceof int interface is lambda long mutable namespace native new nonlocal not null "
            + "operator or package pass private protected public raise register return self short signed "
            + "sizeof static strictfp struct super switch synchronized template this throw throws transient "
            + "true try typedef typename union unsigned using virtual void volatile while with xor yield "
            + "None True False compl bitand bitor "
            + "main Main Solution String System args solution result testCount testNo row col idx "
            + "readToken readLine tokens reader line string vector cin cout getline size "
            + "print range len list str join").split(" "));

    /** Parses and validates; any problem is reported as a readable IllegalArgumentException. */
    public static FunctionSpec parse(String json) {
        FunctionSpec spec;
        try {
            spec = MAPPER.readValue(json, FunctionSpec.class);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("not a valid function spec: " + e.getOriginalMessage());
        }
        if (spec == null) {
            throw new IllegalArgumentException("function spec is empty");
        }
        spec.validate();
        return spec;
    }

    void validate() {
        requireIdentifier(name, "name");
        require(returns != null && RETURN_TYPES.contains(returns),
                "\"returns\" must be one of " + sorted(RETURN_TYPES));
        require(input != null && !input.isEmpty(), "\"input\" must list at least one value");

        Set<String> seen = new HashSet<>();
        Set<String> ints = new HashSet<>();
        for (Input in : input) {
            require(in != null, "\"input\" contains an empty entry");
            requireIdentifier(in.name(), "input name");
            require(!in.name().equals(name), "input \"" + in.name() + "\" has the same name as the function");
            require(seen.add(in.name()), "input \"" + in.name() + "\" is listed twice");
            require(in.type() != null && INPUT_TYPES.contains(in.type()),
                    "input \"" + in.name() + "\": type must be one of " + sorted(INPUT_TYPES));
            if (in.isArray()) {
                requireSize(in.size(), "size", in, ints);
            } else if (in.isGrid()) {
                requireSize(in.rows(), "rows", in, ints);
                requireSize(in.cols(), "cols", in, ints);
            }
            if (in.type().equals("int")) {
                ints.add(in.name());
            }
        }
        require(input.stream().anyMatch(Input::pass), "at least one input must be passed to the function");

        require(until == null || !multiTest, "use either \"multiTest\" or \"until\", not both");
        if (until != null) {
            requireText(until, "until");
            require(input.get(0).type().equals("string") && !until.contains(" "),
                    "\"until\" needs a one-word sentinel and a first input of type string");
        }
        if (trueText != null) {
            requireText(trueText, "trueText");
        }
        if (falseText != null) {
            requireText(falseText, "falseText");
        }
        require(separator == null || separator.equals("space") || separator.equals("newline"),
                "\"separator\" must be \"space\" or \"newline\"");
    }

    List<Input> parameters() {
        return input.stream().filter(Input::pass).toList();
    }

    String trueOutput() {
        return trueText == null ? "true" : trueText;
    }

    String falseOutput() {
        return falseText == null ? "false" : falseText;
    }

    /** Escaped form, valid inside a string literal in all three languages. */
    String separatorLiteral() {
        return "newline".equals(separator) ? "\\n" : " ";
    }

    private static void requireSize(String value, String field, Input in, Set<String> ints) {
        require(value != null && (ints.contains(value) || NUMBER.matcher(value).matches()),
                "input \"" + in.name() + "\": \"" + field
                        + "\" must be a positive number or the name of an earlier int input");
    }

    private static void requireIdentifier(String value, String field) {
        require(value != null && IDENTIFIER.matcher(value).matches(),
                field + " must be letters and digits, starting with a letter");
        require(!RESERVED.contains(value), field + " \"" + value + "\" is a reserved word");
    }

    private static void requireText(String value, String field) {
        require(SAFE_TEXT.matcher(value).matches(), "\"" + field + "\" contains unsupported characters");
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }

    private static List<String> sorted(Set<String> values) {
        return values.stream().sorted().toList();
    }
}
