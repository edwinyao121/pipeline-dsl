package com.jerkins.dsl.validation;

import com.jerkins.dsl.model.DslModel;
import com.jerkins.dsl.model.DslParseResult;
import com.jerkins.dsl.model.DslParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DslValidationTest {

    @Test
    void parserConvertsLegalDslToInternalModel() throws IOException {
        DslParseResult parsed = new DslParser().parse(readResource("/dsl/samples/java-maven-pipeline.json"));

        assertTrue(parsed.getValidationResult().isValid());
        DslModel model = parsed.getModel();
        assertNotNull(model);
        assertEquals("1.0", model.getVersion());
        assertEquals("java-maven-build", model.getPipeline().getName());
        assertEquals("label", model.getPipeline().getAgent().getType());
        assertEquals(3, model.getPipeline().getParameters().size());
        assertEquals("BRANCH", model.getPipeline().getParameters().get(0).getName());
        assertEquals("main", model.getPipeline().getParameters().get(0).getDefaultValue().asText());
        assertEquals(2, model.getPipeline().getEnvironment().size());
        assertEquals("APP_NAME", model.getPipeline().getEnvironment().get(0).getKey());
        assertEquals(3, model.getPipeline().getStages().size());
        assertEquals("checkoutCode", model.getPipeline().getStages().get(0).getSteps().get(0).getType());
        assertEquals("${params.BRANCH}", model.getPipeline().getStages().get(0).getSteps().get(0).getField("branch").asText());
        assertEquals(1, model.getPipeline().getPost().getSteps("success").size());
    }

    @Test
    void parserReportsInvalidJsonBeforeValidationRules() {
        ValidationResult result = new DslParser().parse("{").getValidationResult();

        assertFalse(result.isValid());
        assertIssue(result, "version", "INVALID_TYPE", "error");
        assertEquals(1, result.getErrors().size());
    }

    @Test
    void structureValidationReportsMissingAndInvalidFields() {
        ValidationResult result = new DslValidator().validate("{\"version\":\"2.0\",\"pipeline\":{\"agent\":{\"type\":\"none\"},\"stages\":[]}}");

        assertFalse(result.isValid());
        assertIssue(result, "version", "UNSUPPORTED_VERSION", "error");
        assertIssue(result, "pipeline.name", "REQUIRED", "error");
        assertIssue(result, "pipeline.agent.type", "INVALID_ENUM", "error");
        assertIssue(result, "pipeline.stages", "EMPTY_ARRAY", "error");
    }

    @Test
    void structureValidationDistinguishesInvalidTypesFromMissingFields() {
        String json = "{\"version\":1,\"pipeline\":{\"name\":false,\"agent\":{\"type\":\"any\"},\"stages\":[{\"name\":\"Build\",\"type\":\"normal\",\"steps\":[{\"type\":\"echo\",\"message\":1}]}]}}";

        ValidationResult result = new DslValidator().validate(json);

        assertFalse(result.isValid());
        assertIssue(result, "version", "INVALID_TYPE", "error");
        assertIssue(result, "pipeline.name", "INVALID_TYPE", "error");
        assertIssue(result, "pipeline.stages[0].steps[0].message", "INVALID_TYPE", "error");
    }

    @Test
    void structureValidationRejectsUnknownFields() {
        String json = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"unknown-fields\",\"agent\":{\"type\":\"any\",\"docker\":\"maven\"},\"displayName\":\"bad\",\"stages\":[{\"name\":\"Build\",\"type\":\"normal\",\"steps\":[{\"type\":\"echo\",\"message\":\"hi\",\"color\":\"red\"}]}]}}";

        ValidationResult result = new DslValidator().validate(json);

        assertFalse(result.isValid());
        assertIssue(result, "pipeline.displayName", "UNKNOWN_FIELD", "error");
        assertIssue(result, "pipeline.agent.docker", "UNKNOWN_FIELD", "error");
        assertIssue(result, "pipeline.stages[0].steps[0].color", "UNKNOWN_FIELD", "error");
    }

    @Test
    void stepValidatorRegistryAggregatesP0StepFieldErrors() {
        String json = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"bad-steps\",\"agent\":{\"type\":\"any\"},\"stages\":[{\"name\":\"Build\",\"type\":\"normal\",\"steps\":[{\"type\":\"echo\"},{\"type\":\"checkoutCode\",\"repoUrl\":\"https://git.example.com/acme/app.git\"},{\"type\":\"mavenBuild\",\"goals\":\"\"}]}]}}";

        ValidationResult result = new DslValidator().validate(json);

        assertFalse(result.isValid());
        assertIssue(result, "pipeline.stages[0].steps[0].message", "REQUIRED", "error");
        assertIssue(result, "pipeline.stages[0].steps[1].branch", "REQUIRED", "error");
        assertIssue(result, "pipeline.stages[0].steps[2].goals", "REQUIRED", "error");
    }

    @Test
    void businessValidationReportsDuplicateNamesAndEmptyChoices() {
        String json = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"business\",\"agent\":{\"type\":\"any\"},\"parameters\":[{\"type\":\"choice\",\"name\":\"TARGET\",\"choices\":[]},{\"type\":\"string\",\"name\":\"TARGET\"}],\"environment\":[{\"key\":\"APP\",\"value\":\"a\"},{\"key\":\"APP\",\"value\":\"b\"}],\"stages\":[{\"name\":\"Build\",\"type\":\"normal\",\"steps\":[{\"type\":\"echo\",\"message\":\"one\"}]},{\"name\":\"Build\",\"type\":\"normal\",\"steps\":[{\"type\":\"echo\",\"message\":\"two\"}]}]}}";

        ValidationResult result = new DslValidator().validate(json);

        assertFalse(result.isValid());
        assertIssue(result, "pipeline.parameters[0].choices", "EMPTY_ARRAY", "error");
        assertIssue(result, "pipeline.parameters[1].name", "DUPLICATE_NAME", "error");
        assertIssue(result, "pipeline.environment[1].key", "DUPLICATE_NAME", "error");
        assertIssue(result, "pipeline.stages[1].name", "DUPLICATE_NAME", "error");
    }

    @Test
    void securityValidationBlocksUnknownStepDangerousCommandsReservedEnvironmentAndGroovyInjection() {
        String json = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"security\",\"agent\":{\"type\":\"any\"},\"environment\":[{\"key\":\"BUILD_NUMBER\",\"value\":\"1\"},{\"key\":\"SAFE\",\"value\":\"${new File('/tmp/x').text}\"}],\"stages\":[{\"name\":\"Build\",\"type\":\"normal\",\"steps\":[{\"type\":\"dockerBuild\",\"image\":\"app\"},{\"type\":\"shell\",\"command\":\"rm -rf /\"},{\"type\":\"bat\",\"command\":\"shutdown /s\"},{\"type\":\"checkoutCode\",\"repoUrl\":\"https://git.example.com/acme/app.git\",\"branch\":\"${evaluate('main')}\"}]}]}}";

        ValidationResult result = new DslValidator().validate(json);

        assertFalse(result.isValid());
        assertIssue(result, "pipeline.environment[0].key", "RESERVED_ENVIRONMENT_KEY", "error");
        assertIssue(result, "pipeline.environment[1].value", "GROOVY_INJECTION_RISK", "error");
        assertIssue(result, "pipeline.stages[0].steps[0].type", "UNKNOWN_STEP", "error");
        assertIssue(result, "pipeline.stages[0].steps[1].command", "DANGEROUS_COMMAND", "error");
        assertIssue(result, "pipeline.stages[0].steps[2].command", "DANGEROUS_COMMAND", "error");
        assertIssue(result, "pipeline.stages[0].steps[3].branch", "INVALID_VARIABLE_REFERENCE", "error");
    }

    @Test
    void warningOnlyValidationRemainsValidForPreview() {
        String json = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"preview\",\"agent\":{\"type\":\"any\"},\"stages\":[{\"name\":\"Deploy Production\",\"type\":\"normal\",\"steps\":[{\"type\":\"echo\",\"message\":\"review\"}]}]}}";

        ValidationResult result = new DslValidator().validate(json);

        assertTrue(result.isValid());
        assertEquals(0, result.getErrors().size());
        assertIssue(result, "pipeline.stages[0].name", "BEST_PRACTICE_WARNING", "warning");
    }

    private static void assertIssue(ValidationResult result, String path, String code, String severity) {
        for (ValidationIssue issue : result.getIssues()) {
            if (path.equals(issue.getPath()) && code.equals(issue.getCode()) && severity.equals(issue.getSeverity())) {
                return;
            }
        }
        throw new AssertionError("Missing issue " + path + " " + code + " " + severity + " in " + result.getIssues());
    }

    private static String readResource(String path) throws IOException {
        InputStream input = DslValidationTest.class.getResourceAsStream(path);
        assertNotNull(input, path);
        try {
            byte[] bytes = new byte[input.available()];
            int count = input.read(bytes);
            return new String(bytes, 0, count, "UTF-8");
        } finally {
            input.close();
        }
    }
}
