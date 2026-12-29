package com.codingjudge.template;

import com.codingjudge.model.enums.Language;
import com.codingjudge.template.FunctionSpec.Input;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Turns a {@link FunctionSpec} into starter code plus a driver per language.
 *
 * <p>The driver always goes <em>after</em> the student's code, so line numbers in
 * compiler errors and stack traces match what the student sees in the editor.
 * For Java that means the driver cannot use imports and must qualify names.
 */
public final class FunctionTemplateGenerator {

    private static final String BANNER = "---------- I/O code (provided, no need to edit) ----------";

    private FunctionTemplateGenerator() {
    }

    public static Map<Language, FunctionTemplate> generate(FunctionSpec spec) {
        Map<Language, FunctionTemplate> templates = new EnumMap<>(Language.class);
        templates.put(Language.JAVA, new FunctionTemplate(javaStarter(spec), javaDriver(spec)));
        templates.put(Language.CPP, new FunctionTemplate(cppStarter(spec), cppDriver(spec)));
        templates.put(Language.PYTHON, new FunctionTemplate(pythonStarter(spec), pythonDriver(spec)));
        return templates;
    }

    /** Indentation-aware line writer. */
    private static final class Code {
        private final StringBuilder text = new StringBuilder();
        private int depth;

        Code line(String line) {
            if (!line.isEmpty()) {
                text.append("    ".repeat(depth)).append(line);
            }
            text.append('\n');
            return this;
        }

        Code open(String line) {
            line(line);
            depth++;
            return this;
        }

        Code close(String line) {
            depth--;
            return line(line);
        }

        Code dedent() {
            depth--;
            return this;
        }

        @Override
        public String toString() {
            return text.toString();
        }
    }

    // ---------- Java ----------

    private static String javaType(String type) {
        return type.replace("string", "String").replace("line", "String").replace("bool", "boolean");
    }

    private static String javaStarter(FunctionSpec spec) {
        String params = spec.parameters().stream()
                .map(p -> javaType(p.type()) + " " + p.name())
                .collect(Collectors.joining(", "));
        String fallback = switch (spec.returns()) {
            case "int", "long" -> "0";
            case "bool" -> "false";
            case "string" -> "\"\"";
            default -> "new " + javaType(spec.returns()).replace("[]", "[0]");
        };
        return new Code()
                .line("import java.util.*;")
                .line("")
                .open("class Solution {")
                .open("public " + javaType(spec.returns()) + " " + spec.name() + "(" + params + ") {")
                .line("// Write your code here")
                .line("return " + fallback + ";")
                .close("}")
                .close("}")
                .toString();
    }

    private static String javaRead(String elementType) {
        return switch (elementType) {
            case "int" -> "Integer.parseInt(readToken())";
            case "long" -> "Long.parseLong(readToken())";
            case "line" -> "readLine()";
            default -> "readToken()";
        };
    }

    private static String javaDriver(FunctionSpec spec) {
        Code code = new Code()
                .line("// " + BANNER)
                .open("public class Main {")
                .line("static java.io.BufferedReader reader =")
                .line("        new java.io.BufferedReader(new java.io.InputStreamReader(System.in));")
                .line("static java.util.StringTokenizer tokens;")
                .line("")
                .open("static String readToken() throws java.io.IOException {")
                .open("while (tokens == null || !tokens.hasMoreTokens()) {")
                .line("String line = reader.readLine();")
                .line("if (line == null) return null;")
                .line("tokens = new java.util.StringTokenizer(line);")
                .close("}")
                .line("return tokens.nextToken();")
                .close("}")
                .line("");
        if (usesLines(spec)) {
            code.open("static String readLine() throws java.io.IOException {")
                    .line("tokens = null;")
                    .line("String line = reader.readLine();")
                    .line("return line == null ? \"\" : line;")
                    .close("}")
                    .line("");
        }
        code.open("public static void main(String[] args) throws Exception {");
        if (spec.multiTest()) {
            code.line("int testCount = Integer.parseInt(readToken());")
                    .open("for (int testNo = 0; testNo < testCount; testNo++) {");
        } else if (spec.until() != null) {
            code.open("while (true) {");
        }
        for (int i = 0; i < spec.input().size(); i++) {
            Input in = spec.input().get(i);
            String type = javaType(in.type());
            String read = javaRead(in.elementType());
            if (in.isGrid()) {
                String element = javaType(in.elementType());
                code.line(type + " " + in.name() + " = new " + element
                                + "[" + in.rows() + "][" + in.cols() + "];")
                        .open("for (int row = 0; row < " + in.rows() + "; row++) {")
                        .open("for (int col = 0; col < " + in.cols() + "; col++) {")
                        .line(in.name() + "[row][col] = " + read + ";")
                        .close("}")
                        .close("}");
            } else if (in.isArray()) {
                code.line(type + " " + in.name() + " = new " + javaType(in.elementType())
                                + "[" + in.size() + "];")
                        .open("for (int idx = 0; idx < " + in.size() + "; idx++) {")
                        .line(in.name() + "[idx] = " + read + ";")
                        .close("}");
            } else {
                code.line(type + " " + in.name() + " = " + read + ";");
            }
            if (i == 0 && spec.until() != null) {
                code.line("if (" + in.name() + " == null || " + in.name()
                        + ".equals(\"" + spec.until() + "\")) break;");
            }
        }
        code.line(javaType(spec.returns()) + " result = new Solution()." + call(spec) + ";");
        if (spec.returns().endsWith("[]")) {
            code.line("StringBuilder line = new StringBuilder();")
                    .open("for (int idx = 0; idx < result.length; idx++) {")
                    .line("if (idx > 0) line.append(\"" + spec.separatorLiteral() + "\");")
                    .line("line.append(result[idx]);")
                    .close("}")
                    .line("System.out.println(line);");
        } else if (spec.returns().equals("bool")) {
            code.line("System.out.println(result ? \"" + spec.trueOutput() + "\" : \""
                    + spec.falseOutput() + "\");");
        } else {
            code.line("System.out.println(result);");
        }
        if (repeats(spec)) {
            code.close("}");
        }
        return code.close("}").close("}").toString();
    }

    // ---------- C++ ----------

    private static String cppType(String type) {
        String base = switch (type.replace("[]", "")) {
            case "long" -> "long long";
            case "line" -> "string";
            default -> type.replace("[]", "");
        };
        if (type.endsWith("[][]")) {
            return "vector<vector<" + base + ">>";
        }
        return type.endsWith("[]") ? "vector<" + base + ">" : base;
    }

    private static String cppStarter(FunctionSpec spec) {
        String params = spec.parameters().stream()
                .map(p -> cppType(p.type()) + (p.type().endsWith("[]") ? "& " : " ") + p.name())
                .collect(Collectors.joining(", "));
        String fallback = switch (spec.returns()) {
            case "int", "long" -> "0";
            case "bool" -> "false";
            case "string" -> "\"\"";
            default -> "{}";
        };
        return new Code()
                .line("#include <bits/stdc++.h>")
                .line("using namespace std;")
                .line("")
                .line("class Solution {")
                .open("public:")
                .open(cppType(spec.returns()) + " " + spec.name() + "(" + params + ") {")
                .line("// Write your code here")
                .line("return " + fallback + ";")
                .close("}")
                .close("};")
                .toString();
    }

    private static String cppDriver(FunctionSpec spec) {
        Code code = new Code().line("// " + BANNER);
        if (usesLines(spec)) {
            code.open("static string readLine() {")
                    .line("string line;")
                    .line("getline(cin, line);")
                    .line("if (!line.empty() && line.back() == '\\r') line.pop_back();")
                    .line("return line;")
                    .close("}")
                    .line("");
        }
        code.open("int main() {")
                .line("ios::sync_with_stdio(false);")
                .line("cin.tie(nullptr);");
        if (spec.multiTest()) {
            code.line("int testCount;")
                    .line("cin >> testCount;")
                    .open("for (int testNo = 0; testNo < testCount; testNo++) {");
        } else if (spec.until() != null) {
            code.open("while (true) {");
        }
        // cin >> leaves the rest of its line behind; a getline after it must skip that first.
        boolean midLine = spec.multiTest();
        // A leading line input follows the count in the first case, but follows the
        // previous case's last input afterwards, so the skip may apply only once.
        if (spec.multiTest() && isLine(spec.input().get(0))) {
            boolean endsWithLine = isLine(spec.input().get(spec.input().size() - 1));
            code.line(endsWithLine ? "if (testNo == 0) readLine();" : "readLine();");
            midLine = false;
        }
        for (int i = 0; i < spec.input().size(); i++) {
            Input in = spec.input().get(i);
            String type = cppType(in.type());
            if (isLine(in)) {
                if (midLine) {
                    code.line("readLine();  // finish the current line");
                }
                code.line("string " + in.name() + " = readLine();");
                midLine = false;
                continue;
            }
            midLine = true;
            if (in.isGrid()) {
                code.line(type + " " + in.name() + "(" + in.rows() + ", vector<"
                                + cppType(in.elementType()) + ">(" + in.cols() + "));")
                        .line("for (auto& row : " + in.name() + ")")
                        .line("    for (auto& col : row) cin >> col;");
            } else if (in.isArray()) {
                code.line(type + " " + in.name() + "(" + in.size() + ");")
                        .line("for (auto& idx : " + in.name() + ") cin >> idx;");
            } else {
                code.line(type + " " + in.name() + ";");
                if (i == 0 && spec.until() != null) {
                    code.line("if (!(cin >> " + in.name() + ") || " + in.name()
                            + " == \"" + spec.until() + "\") break;");
                } else {
                    code.line("cin >> " + in.name() + ";");
                }
            }
        }
        code.line(cppType(spec.returns()) + " result = Solution()." + call(spec) + ";");
        if (spec.returns().endsWith("[]")) {
            code.open("for (size_t idx = 0; idx < result.size(); idx++) {")
                    .line("if (idx > 0) cout << \"" + spec.separatorLiteral() + "\";")
                    .line("cout << result[idx];")
                    .close("}")
                    .line("cout << \"\\n\";");
        } else if (spec.returns().equals("bool")) {
            code.line("cout << (result ? \"" + spec.trueOutput() + "\" : \""
                    + spec.falseOutput() + "\") << \"\\n\";");
        } else {
            code.line("cout << result << \"\\n\";");
        }
        if (repeats(spec)) {
            code.close("}");
        }
        return code.line("return 0;").close("}").toString();
    }

    // ---------- Python ----------

    private static String pythonType(String type) {
        String base = switch (type.replace("[]", "")) {
            case "int", "long" -> "int";
            case "bool" -> "bool";
            default -> "str";
        };
        if (type.endsWith("[][]")) {
            return "List[List[" + base + "]]";
        }
        return type.endsWith("[]") ? "List[" + base + "]" : base;
    }

    private static String pythonStarter(FunctionSpec spec) {
        String params = spec.parameters().stream()
                .map(p -> ", " + p.name() + ": " + pythonType(p.type()))
                .collect(Collectors.joining());
        String fallback = switch (spec.returns()) {
            case "int", "long" -> "0";
            case "bool" -> "False";
            case "string" -> "\"\"";
            default -> "[]";
        };
        return new Code()
                .line("from typing import List")
                .line("")
                .open("class Solution:")
                .open("def " + spec.name() + "(self" + params + ") -> " + pythonType(spec.returns()) + ":")
                .line("# Write your code here")
                .line("return " + fallback)
                .toString();
    }

    private static String pythonRead(String elementType) {
        return switch (elementType) {
            case "int", "long" -> "int(_read_token())";
            case "line" -> "_read_line()";
            default -> "_read_token()";
        };
    }

    private static String pythonDriver(FunctionSpec spec) {
        Code code = new Code()
                .line("# " + BANNER)
                .line("import sys")
                .line("")
                .line("_tokens = []")
                .line("")
                .open("def _read_token():")
                .open("while not _tokens:")
                .line("line = sys.stdin.readline()")
                .open("if not line:")
                .line("return None")
                .dedent()
                .line("_tokens.extend(reversed(line.split()))")
                .dedent()
                .line("return _tokens.pop()")
                .dedent()
                .line("");
        if (usesLines(spec)) {
            code.open("def _read_line():")
                    .line("_tokens.clear()")
                    .line("return sys.stdin.readline().rstrip(\"\\r\\n\")")
                    .dedent()
                    .line("");
        }
        code.open("def _main():");
        if (spec.multiTest()) {
            code.open("for _ in range(int(_read_token())):");
        } else if (spec.until() != null) {
            code.open("while True:");
        }
        for (int i = 0; i < spec.input().size(); i++) {
            Input in = spec.input().get(i);
            String read = pythonRead(in.elementType());
            if (in.isGrid()) {
                code.line(in.name() + " = [[" + read + " for _ in range(" + in.cols()
                        + ")] for _ in range(" + in.rows() + ")]");
            } else if (in.isArray()) {
                code.line(in.name() + " = [" + read + " for _ in range(" + in.size() + ")]");
            } else {
                code.line(in.name() + " = " + read);
            }
            if (i == 0 && spec.until() != null) {
                code.open("if " + in.name() + " is None or " + in.name() + " == \"" + spec.until() + "\":")
                        .line("break")
                        .dedent();
            }
        }
        code.line("result = Solution()." + call(spec));
        if (spec.returns().endsWith("[]")) {
            code.line("print(\"" + spec.separatorLiteral() + "\".join(str(x) for x in result))");
        } else if (spec.returns().equals("bool")) {
            code.line("print(\"" + spec.trueOutput() + "\" if result else \"" + spec.falseOutput() + "\")");
        } else {
            code.line("print(result)");
        }
        code.dedent();
        if (repeats(spec)) {
            code.dedent();
        }
        return code.line("")
                .open("if __name__ == \"__main__\":")
                .line("_main()")
                .toString();
    }

    // ---------- Shared ----------

    private static String call(FunctionSpec spec) {
        List<String> names = spec.parameters().stream().map(Input::name).toList();
        return spec.name() + "(" + String.join(", ", names) + ")";
    }

    private static boolean isLine(Input in) {
        return in.type().equals("line");
    }

    private static boolean usesLines(FunctionSpec spec) {
        return spec.input().stream().anyMatch(FunctionTemplateGenerator::isLine);
    }

    private static boolean repeats(FunctionSpec spec) {
        return spec.multiTest() || spec.until() != null;
    }
}
