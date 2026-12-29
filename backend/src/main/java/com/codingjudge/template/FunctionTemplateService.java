package com.codingjudge.template;

import com.codingjudge.model.entity.Problem;
import com.codingjudge.model.enums.Language;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;

/**
 * Finds a problem's function-mode templates: its own imported spec first, then
 * the specs bundled in {@code function-specs.json} for problems that predate it.
 */
@Service
public class FunctionTemplateService {

    private static final Logger LOG = LoggerFactory.getLogger(FunctionTemplateService.class);
    private static final String BUNDLED = "/function-specs.json";

    private final Map<String, String> bundledSpecs = loadBundledSpecs();

    /** Null when the problem only supports writing the full program. */
    public Map<Language, FunctionTemplate> templatesFor(Problem problem) {
        String json = problem.getFunctionSpec() != null
                ? problem.getFunctionSpec()
                : bundledSpecs.get(problem.getSlug());
        if (json == null) {
            return null;
        }
        try {
            return FunctionTemplateGenerator.generate(FunctionSpec.parse(json));
        } catch (IllegalArgumentException e) {
            // Function mode is optional: a bad spec must not take the problem page down.
            LOG.error("Ignoring function spec of problem {}: {}", problem.getSlug(), e.getMessage());
            return null;
        }
    }

    static Map<String, String> loadBundledSpecs() {
        try (InputStream in = FunctionTemplateService.class.getResourceAsStream(BUNDLED)) {
            JsonNode root = new ObjectMapper().readTree(in);
            Map<String, String> specs = new HashMap<>();
            root.fields().forEachRemaining(e -> specs.put(e.getKey(), e.getValue().toString()));
            return specs;
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + BUNDLED, e);
        }
    }
}
