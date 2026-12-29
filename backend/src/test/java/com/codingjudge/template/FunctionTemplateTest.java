package com.codingjudge.template;

import com.codingjudge.model.entity.Problem;
import com.codingjudge.model.enums.Language;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import javax.tools.ToolProvider;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Only the Java output can be compiled here; C++ and Python correctness has to
 * be checked against the real sandbox image.
 */
class FunctionTemplateTest {

    static Stream<Map.Entry<String, String>> bundledSpecs() {
        return FunctionTemplateService.loadBundledSpecs().entrySet().stream();
    }

    @ParameterizedTest
    @MethodSource("bundledSpecs")
    void everyBundledSpecYieldsACompleteProgramPerLanguage(Map.Entry<String, String> entry,
                                                            @TempDir Path dir) throws Exception {
        Map<Language, FunctionTemplate> templates =
                FunctionTemplateGenerator.generate(FunctionSpec.parse(entry.getValue()));

        assertThat(templates).containsOnlyKeys(Language.values());
        assertThat(templates.get(Language.CPP).driverCode()).contains("int main()");
        assertThat(templates.get(Language.PYTHON).driverCode()).contains("__main__");
        assertCompiles(templates.get(Language.JAVA), dir);
    }

    @Test
    void everyTypeCombinationCompilesInJava(@TempDir Path dir) throws Exception {
        assertCompiles(FunctionTemplateGenerator.generate(FunctionSpec.parse("""
                {"name":"solve","returns":"string[]","multiTest":true,"input":[
                  {"name":"title","type":"line"},{"name":"n","type":"int"},{"name":"big","type":"long"},
                  {"name":"word","type":"string"},{"name":"a","type":"long[]","size":"n"},
                  {"name":"words","type":"string[]","size":"4"},
                  {"name":"grid","type":"long[][]","rows":"n","cols":"2"}]}
                """)).get(Language.JAVA), dir);
    }

    @Test
    void starterHidesInputOutputAndUnpassedSizes() {
        FunctionTemplate java = FunctionTemplateGenerator.generate(FunctionSpec.parse("""
                {"name":"total","returns":"long","input":[
                  {"name":"n","type":"int","pass":false},{"name":"a","type":"int[]","size":"n"}]}
                """)).get(Language.JAVA);

        assertThat(java.starterCode()).contains("public long total(int[] a)").doesNotContain("System.in");
        assertThat(java.driverCode()).contains("new Solution().total(a)");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "not json",
            "null",
            "{\"name\":\"f\",\"returns\":\"int\",\"input\":[]}",
            "{\"name\":\"f\",\"returns\":\"double\",\"input\":[{\"name\":\"a\",\"type\":\"int\"}]}",
            "{\"name\":\"class\",\"returns\":\"int\",\"input\":[{\"name\":\"a\",\"type\":\"int\"}]}",
            "{\"name\":\"f\",\"returns\":\"int\",\"input\":[{\"name\":\"a\",\"type\":\"int[]\",\"size\":\"n\"}]}",
            "{\"name\":\"f\",\"returns\":\"int\",\"typo\":1,\"input\":[{\"name\":\"a\",\"type\":\"int\"}]}",
            "{\"name\":\"f(){}\",\"returns\":\"int\",\"input\":[{\"name\":\"a\",\"type\":\"int\"}]}",
            "{\"name\":\"f\",\"returns\":\"bool\",\"trueText\":\"\\\");evil(\",\"input\":[{\"name\":\"a\",\"type\":\"int\"}]}"
    })
    void rejectsInvalidSpecs(String json) {
        assertThatThrownBy(() -> FunctionSpec.parse(json)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void serviceUsesStoredSpecThenBundledThenNothing() {
        FunctionTemplateService service = new FunctionTemplateService();
        Problem problem = new Problem();

        problem.setSlug("no-such-problem");
        assertThat(service.templatesFor(problem)).isNull();

        problem.setSlug("frog-1");
        assertThat(service.templatesFor(problem).get(Language.JAVA).starterCode()).contains("minCost");

        problem.setFunctionSpec(
                "{\"name\":\"custom\",\"returns\":\"int\",\"input\":[{\"name\":\"a\",\"type\":\"int\"}]}");
        assertThat(service.templatesFor(problem).get(Language.JAVA).starterCode()).contains("custom");

        problem.setFunctionSpec("broken");
        assertThat(service.templatesFor(problem)).isNull();
    }

    private static void assertCompiles(FunctionTemplate template, Path dir) throws Exception {
        Path source = dir.resolve("Main.java");
        Files.writeString(source, template.starterCode() + "\n" + template.driverCode());
        ByteArrayOutputStream errors = new ByteArrayOutputStream();
        int exit = ToolProvider.getSystemJavaCompiler()
                .run(null, null, errors, "-proc:none", "-d", dir.toString(), source.toString());
        assertThat(exit).as(errors.toString()).isZero();
    }
}
