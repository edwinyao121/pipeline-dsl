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
        ValidationResult result = new DslValidator().validate("{\"version\":\"2.0\",\"pipeline\":{\"agent\":{\"type\":\"docker\"},\"stages\":[]}}");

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
        String json = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"security\",\"agent\":{\"type\":\"any\"},\"environment\":[{\"key\":\"BUILD_NUMBER\",\"value\":\"1\"},{\"key\":\"SAFE\",\"value\":\"${new File('/tmp/x').text}\"}],\"stages\":[{\"name\":\"Build\",\"type\":\"normal\",\"steps\":[{\"type\":\"uploadArtifact\",\"path\":\"target/app.jar\"},{\"type\":\"shell\",\"command\":\"rm -rf /\"},{\"type\":\"bat\",\"command\":\"shutdown /s\"},{\"type\":\"checkoutCode\",\"repoUrl\":\"https://git.example.com/acme/app.git\",\"branch\":\"${evaluate('main')}\"}]}]}}";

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
    void shellOutputVariableValidationAcceptsCapturingStdoutToEnvironment() {
        String json = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"shell-output\",\"agent\":{\"type\":\"any\"},\"stages\":["
                + "{\"name\":\"Capture\",\"type\":\"normal\",\"steps\":[{\"type\":\"shell\",\"command\":\"git rev-parse HEAD\",\"outputVariable\":\"APP_VERSION\"}]},"
                + "{\"name\":\"Use\",\"type\":\"normal\",\"steps\":[{\"type\":\"echo\",\"message\":\"version ${env.APP_VERSION}\"}]}"
                + "]}}";

        ValidationResult result = new DslValidator().validate(json);

        assertTrue(result.isValid(), result.getIssues().toString());
    }

    @Test
    void shellOutputVariableValidationRejectsUnsafeNamesTypesAndCollisions() {
        String json = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"shell-output-bad\",\"agent\":{\"type\":\"any\"},"
                + "\"environment\":[{\"key\":\"STATIC_VERSION\",\"value\":\"1.0\"}],\"stages\":["
                + "{\"name\":\"Bad Names\",\"type\":\"normal\",\"steps\":["
                + "{\"type\":\"shell\",\"command\":\"echo one\",\"outputVariable\":\"app_version\"},"
                + "{\"type\":\"shell\",\"command\":\"echo two\",\"outputVariable\":\"_APP_VERSION\"},"
                + "{\"type\":\"shell\",\"command\":\"echo three\",\"outputVariable\":\"APP-VERSION\"},"
                + "{\"type\":\"shell\",\"command\":\"echo four\",\"outputVariable\":\"BUILD_NUMBER\"},"
                + "{\"type\":\"shell\",\"command\":\"echo five\",\"outputVariable\":5},"
                + "{\"type\":\"shell\",\"command\":\"echo six\",\"outputVariable\":\"STATIC_VERSION\"},"
                + "{\"type\":\"shell\",\"command\":\"echo seven\",\"outputVariable\":\"DUPLICATE_VERSION\"},"
                + "{\"type\":\"shell\",\"command\":\"echo eight\",\"outputVariable\":\"DUPLICATE_VERSION\"}"
                + "]}]}}";

        ValidationResult result = new DslValidator().validate(json);

        assertFalse(result.isValid());
        assertIssue(result, "pipeline.stages[0].steps[0].outputVariable", "INVALID_VARIABLE_NAME", "error");
        assertIssue(result, "pipeline.stages[0].steps[1].outputVariable", "INVALID_VARIABLE_NAME", "error");
        assertIssue(result, "pipeline.stages[0].steps[2].outputVariable", "INVALID_VARIABLE_NAME", "error");
        assertIssue(result, "pipeline.stages[0].steps[3].outputVariable", "RESERVED_ENVIRONMENT_KEY", "error");
        assertIssue(result, "pipeline.stages[0].steps[4].outputVariable", "INVALID_TYPE", "error");
        assertIssue(result, "pipeline.stages[0].steps[5].outputVariable", "DUPLICATE_NAME", "error");
        assertIssue(result, "pipeline.stages[0].steps[7].outputVariable", "DUPLICATE_NAME", "error");
    }

    @Test
    void warningOnlyValidationRemainsValidForPreview() {
        String json = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"preview\",\"agent\":{\"type\":\"any\"},\"stages\":[{\"name\":\"Deploy Production\",\"type\":\"normal\",\"steps\":[{\"type\":\"echo\",\"message\":\"review\"}]}]}}";

        ValidationResult result = new DslValidator().validate(json);

        assertTrue(result.isValid());
        assertEquals(0, result.getErrors().size());
        assertIssue(result, "pipeline.stages[0].name", "BEST_PRACTICE_WARNING", "warning");
    }

    @Test
    void phase4AcceptsCredentialEnvironmentWhenAndP1Steps() throws IOException {
        ValidationResult result = new DslValidator().validate(readResource("/dsl/samples/java-release-pipeline.json"));

        assertTrue(result.isValid(), result.getIssues().toString());
        assertEquals(0, result.getErrors().size());
    }

    @Test
    void credentialEnvironmentRequiresEitherValueOrCredentialId() {
        String json = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"env\",\"agent\":{\"type\":\"any\"},\"environment\":["
                + "{\"key\":\"TOKEN\",\"credentialId\":\"secret-token\"},"
                + "{\"key\":\"BOTH\",\"value\":\"x\",\"credentialId\":\"secret\"},"
                + "{\"key\":\"NEITHER\"}"
                + "],\"stages\":[{\"name\":\"Build\",\"type\":\"normal\",\"steps\":[{\"type\":\"echo\",\"message\":\"hi\"}]}]}}";

        ValidationResult result = new DslValidator().validate(json);

        assertFalse(result.isValid());
        assertIssue(result, "pipeline.environment[1]", "MUTUALLY_EXCLUSIVE_FIELDS", "error");
        assertIssue(result, "pipeline.environment[2].value", "REQUIRED", "error");
    }

    @Test
    void whenSupportsOnlyBranchAndEnvironmentRules() {
        String valid = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"when\",\"agent\":{\"type\":\"any\"},\"stages\":["
                + "{\"name\":\"Main\",\"type\":\"normal\",\"when\":{\"type\":\"branch\",\"pattern\":\"main\"},\"steps\":[{\"type\":\"echo\",\"message\":\"main\"}]},"
                + "{\"name\":\"Prod\",\"type\":\"normal\",\"when\":{\"type\":\"environment\",\"name\":\"TARGET\",\"value\":\"prod\"},\"steps\":[{\"type\":\"echo\",\"message\":\"prod\"}]}"
                + "]}}";
        String invalid = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"when-bad\",\"agent\":{\"type\":\"any\"},\"stages\":["
                + "{\"name\":\"Bad\",\"type\":\"normal\",\"when\":{\"type\":\"expression\",\"script\":\"true\"},\"steps\":[{\"type\":\"echo\",\"message\":\"bad\"}]},"
                + "{\"name\":\"Missing\",\"type\":\"normal\",\"when\":{\"type\":\"branch\"},\"steps\":[{\"type\":\"echo\",\"message\":\"bad\"}]}"
                + "]}}";

        ValidationResult validResult = new DslValidator().validate(valid);
        ValidationResult invalidResult = new DslValidator().validate(invalid);

        assertTrue(validResult.isValid(), validResult.getIssues().toString());
        assertIssue(validResult, "pipeline.stages[0].when.pattern", "BEST_PRACTICE_WARNING", "warning");
        assertFalse(invalidResult.isValid());
        assertIssue(invalidResult, "pipeline.stages[0].when.type", "INVALID_ENUM", "error");
        assertIssue(invalidResult, "pipeline.stages[1].when.pattern", "REQUIRED", "error");
    }

    @Test
    void p1StepsReportMissingRequiredInvalidTypesAndUnknownFields() {
        String json = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"bad-p1\",\"agent\":{\"type\":\"any\"},\"stages\":[{\"name\":\"Build\",\"type\":\"normal\",\"steps\":["
                + "{\"type\":\"npmBuild\",\"script\":\"\"},"
                + "{\"type\":\"dockerBuild\",\"image\":\"demo\",\"extra\":\"bad\"},"
                + "{\"type\":\"dockerPush\"},"
                + "{\"type\":\"archiveArtifacts\",\"artifacts\":1},"
                + "{\"type\":\"junitReport\"},"
                + "{\"type\":\"manualApproval\",\"message\":\"ok\",\"timeoutMinutes\":0},"
                + "{\"type\":\"k8sDeploy\",\"kubeConfigId\":\"kube\",\"namespace\":\"prod\",\"manifest\":\"k8s/deploy.yaml\",\"deployTarget\":\"production\"}"
                + "]}]}}";

        ValidationResult result = new DslValidator().validate(json);

        assertFalse(result.isValid());
        assertIssue(result, "pipeline.stages[0].steps[0].script", "REQUIRED", "error");
        assertIssue(result, "pipeline.stages[0].steps[1].context", "REQUIRED", "error");
        assertIssue(result, "pipeline.stages[0].steps[1].extra", "UNKNOWN_FIELD", "error");
        assertIssue(result, "pipeline.stages[0].steps[2].image", "REQUIRED", "error");
        assertIssue(result, "pipeline.stages[0].steps[3].artifacts", "INVALID_TYPE", "error");
        assertIssue(result, "pipeline.stages[0].steps[4].testResults", "REQUIRED", "error");
        assertIssue(result, "pipeline.stages[0].steps[5].timeoutMinutes", "INVALID_NUMBER", "error");
        assertIssue(result, "pipeline.stages[0].steps[6].deployTarget", "INVALID_ENUM", "error");
    }

    @Test
    void deploymentBusinessRulesWarnForRiskyKeywordsAndErrorOnlyForExplicitProdWithoutApproval() {
        String json = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"deploy\",\"agent\":{\"type\":\"any\"},\"stages\":["
                + "{\"name\":\"Build\",\"type\":\"normal\",\"steps\":[{\"type\":\"dockerPush\",\"image\":\"registry.example.com/demo/app\",\"tag\":\"1.0.0\"}]},"
                + "{\"name\":\"Deploy Production\",\"type\":\"normal\",\"steps\":[{\"type\":\"k8sDeploy\",\"kubeConfigId\":\"kube-prod\",\"namespace\":\"prod-app\",\"manifest\":\"k8s/deploy.yaml\",\"deployTarget\":\"staging\"}]},"
                + "{\"name\":\"Deploy\",\"type\":\"normal\",\"steps\":[{\"type\":\"k8sDeploy\",\"kubeConfigId\":\"kube-prod\",\"namespace\":\"app\",\"manifest\":\"k8s/deploy.yaml\",\"deployTarget\":\"prod\"}]}"
                + "]}}";

        ValidationResult result = new DslValidator().validate(json);

        assertFalse(result.isValid());
        assertIssue(result, "pipeline.stages[0].steps[0]", "BEST_PRACTICE_WARNING", "warning");
        assertIssue(result, "pipeline.stages[1].name", "BEST_PRACTICE_WARNING", "warning");
        assertIssue(result, "pipeline.stages[1].steps[0].namespace", "BEST_PRACTICE_WARNING", "warning");
        assertIssue(result, "pipeline.stages[2].steps[0]", "PROD_DEPLOY_REQUIRES_APPROVAL", "error");
    }

    @Test
    void phase5AcceptsOneLevelParallelAndStageLevelAgents() {
        String json = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"phase5\",\"agent\":{\"type\":\"none\"},\"stages\":["
                + "{\"name\":\"Build Matrix\",\"type\":\"parallel\",\"parallelStages\":["
                + "{\"name\":\"Linux\",\"type\":\"normal\",\"agent\":{\"type\":\"label\",\"label\":\"linux\"},\"when\":{\"type\":\"branch\",\"pattern\":\"feature/*\"},\"steps\":[{\"type\":\"echo\",\"message\":\"linux\"}]},"
                + "{\"name\":\"Windows\",\"type\":\"normal\",\"agent\":{\"type\":\"label\",\"label\":\"windows\"},\"steps\":[{\"type\":\"bat\",\"command\":\"gradlew.bat test\"}]}"
                + "]}"
                + "]}}";

        ValidationResult result = new DslValidator().validate(json);

        assertTrue(result.isValid(), result.getIssues().toString());
    }

    @Test
    void phase5RejectsNestedParallelDuplicateParallelChildrenAndMissingAgentUnderPipelineNone() {
        String json = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"phase5-bad\",\"agent\":{\"type\":\"none\"},\"stages\":["
                + "{\"name\":\"Build\",\"type\":\"normal\",\"steps\":[{\"type\":\"echo\",\"message\":\"missing agent\"}]},"
                + "{\"name\":\"Matrix\",\"type\":\"parallel\",\"parallelStages\":["
                + "{\"name\":\"Linux\",\"type\":\"normal\",\"agent\":{\"type\":\"label\",\"label\":\"linux\"},\"steps\":[{\"type\":\"echo\",\"message\":\"linux\"}]},"
                + "{\"name\":\"Linux\",\"type\":\"normal\",\"agent\":{\"type\":\"label\",\"label\":\"linux\"},\"steps\":[{\"type\":\"echo\",\"message\":\"duplicate\"}]},"
                + "{\"name\":\"Nested\",\"type\":\"parallel\",\"parallelStages\":[{\"name\":\"Inner\",\"type\":\"normal\",\"agent\":{\"type\":\"label\",\"label\":\"linux\"},\"steps\":[{\"type\":\"echo\",\"message\":\"inner\"}]}]}"
                + "]}"
                + "]}}";

        ValidationResult result = new DslValidator().validate(json);

        assertFalse(result.isValid());
        assertIssue(result, "pipeline.stages[0].agent", "AGENT_REQUIRED", "error");
        assertIssue(result, "pipeline.stages[1].parallelStages[1].name", "DUPLICATE_NAME", "error");
        assertIssue(result, "pipeline.stages[1].parallelStages[2].type", "NESTED_PARALLEL_UNSUPPORTED", "error");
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
