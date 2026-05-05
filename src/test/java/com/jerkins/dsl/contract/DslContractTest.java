package com.jerkins.dsl.contract;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DslContractTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void centralizedContractFreezesPhase5Scope() {
        assertEquals("1.0", DslContract.VERSION);
        assertEquals(setOf("any", "label", "none"), new HashSet<String>(DslContract.P0_AGENT_TYPES));
        assertEquals(setOf("string", "choice", "boolean"), new HashSet<String>(DslContract.P0_PARAMETER_TYPES));
        assertEquals(setOf("success", "failure", "always"), new HashSet<String>(DslContract.P0_POST_CONDITIONS));
        assertEquals(setOf("echo", "shell", "bat", "checkoutCode", "mavenBuild", "npmBuild",
                "dockerBuild", "dockerPush", "archiveArtifacts", "junitReport", "manualApproval", "k8sDeploy"),
                new HashSet<String>(DslContract.P0_STEP_TYPES));

        assertFalse(DslContract.P0_UNSUPPORTED_FEATURES.contains("agent none"));
        assertFalse(DslContract.P0_UNSUPPORTED_FEATURES.contains("stage-level agent"));
        assertFalse(DslContract.P0_UNSUPPORTED_FEATURES.contains("parallel"));
        assertFalse(DslContract.P0_UNSUPPORTED_FEATURES.contains("save"));
        assertFalse(DslContract.P0_UNSUPPORTED_FEATURES.contains("run"));
        assertFalse(DslContract.P0_UNSUPPORTED_FEATURES.contains("permission validation"));
        assertFalse(DslContract.P0_UNSUPPORTED_FEATURES.contains("version migration"));
    }

    @Test
    void stepFieldDefinitionsCoverEveryPhase4Step() {
        assertEquals(DslContract.P0_STEP_TYPES, DslContract.P0_STEP_REQUIRED_FIELDS.keySet());
        assertEquals(setOf("message"), new HashSet<String>(DslContract.P0_STEP_REQUIRED_FIELDS.get("echo")));
        assertEquals(setOf("command"), new HashSet<String>(DslContract.P0_STEP_REQUIRED_FIELDS.get("shell")));
        assertEquals(setOf("outputVariable"), new HashSet<String>(DslContract.P0_STEP_OPTIONAL_FIELDS.get("shell")));
        assertEquals(setOf("command"), new HashSet<String>(DslContract.P0_STEP_REQUIRED_FIELDS.get("bat")));
        assertEquals(setOf("repoUrl", "branch"), new HashSet<String>(DslContract.P0_STEP_REQUIRED_FIELDS.get("checkoutCode")));
        assertEquals(setOf("goals"), new HashSet<String>(DslContract.P0_STEP_REQUIRED_FIELDS.get("mavenBuild")));
        assertEquals(setOf("script"), new HashSet<String>(DslContract.P0_STEP_REQUIRED_FIELDS.get("npmBuild")));
        assertEquals(setOf("image", "context"), new HashSet<String>(DslContract.P0_STEP_REQUIRED_FIELDS.get("dockerBuild")));
        assertEquals(setOf("image"), new HashSet<String>(DslContract.P0_STEP_REQUIRED_FIELDS.get("dockerPush")));
        assertEquals(setOf("artifacts"), new HashSet<String>(DslContract.P0_STEP_REQUIRED_FIELDS.get("archiveArtifacts")));
        assertEquals(setOf("testResults"), new HashSet<String>(DslContract.P0_STEP_REQUIRED_FIELDS.get("junitReport")));
        assertEquals(setOf("message"), new HashSet<String>(DslContract.P0_STEP_REQUIRED_FIELDS.get("manualApproval")));
        assertEquals(setOf("kubeConfigId", "namespace", "manifest", "deployTarget"),
                new HashSet<String>(DslContract.P0_STEP_REQUIRED_FIELDS.get("k8sDeploy")));
    }

    @Test
    void schemaEnumsMatchCentralizedContract() throws IOException {
        JsonNode schema = readResourceJson("/dsl/schema/dsl-1.0.schema.json");

        assertEquals(DslContract.VERSION, schema.at("/properties/version/const").asText());
        assertEquals(new HashSet<String>(DslContract.P0_AGENT_TYPES),
                textSet(schema.at("/definitions/agent/properties/type/enum")));
        assertEquals(new HashSet<String>(DslContract.P0_PARAMETER_TYPES),
                constSet(schema.at("/definitions/parameter/oneOf"), "type"));
        assertEquals(new HashSet<String>(DslContract.P0_POST_CONDITIONS),
                fieldNames(schema.at("/definitions/post/properties")));
        assertEquals(new HashSet<String>(DslContract.P0_STEP_TYPES),
                constSet(schema.at("/definitions/step/oneOf"), "type"));
        assertEquals("^[A-Z][A-Z0-9_]{0,63}$", shellStepSchema(schema).at("/properties/outputVariable/pattern").asText());
    }

    @Test
    void legalSamplesStayInsideP0Scope() throws IOException {
        assertLegalP0Sample(readResourceJson("/dsl/samples/minimal-pipeline.json"));
        assertLegalP0Sample(readResourceJson("/dsl/samples/java-maven-pipeline.json"));
        assertLegalP0Sample(readResourceJson("/dsl/samples/java-release-pipeline.json"));
    }

    @Test
    void invalidSamplesUseStableIssueFormat() throws IOException {
        JsonNode root = readResourceJson("/dsl/samples/invalid-dsl-samples.json");
        JsonNode samples = root.path("samples");
        assertTrue(samples.isArray());
        assertTrue(samples.size() >= 6);

        Set<String> coveredCodes = new HashSet<String>();
        Set<String> coveredSeverities = new HashSet<String>();
        for (JsonNode sample : samples) {
            assertFalse(sample.path("name").asText().trim().isEmpty());
            assertTrue(sample.has("dsl"));
            assertTrue(sample.path("expectedIssues").isArray());
            assertTrue(sample.path("expectedIssues").size() > 0);

            for (JsonNode issue : sample.path("expectedIssues")) {
                String path = issue.path("path").asText();
                String code = issue.path("code").asText();
                String severity = issue.path("severity").asText();

                assertTrue(path.matches("^(version|pipeline)(\\.[A-Za-z][A-Za-z0-9]*|\\[[0-9]+])*$"), path);
                assertTrue(DslContract.ERROR_CODES.containsKey(code), code);
                assertTrue(DslContract.SEVERITIES.contains(severity), severity);
                assertFalse(issue.path("message").asText().trim().isEmpty());

                coveredCodes.add(code);
                coveredSeverities.add(severity);
            }
        }

        assertTrue(coveredCodes.contains("REQUIRED"));
        assertTrue(coveredCodes.contains("INVALID_ENUM"));
        assertTrue(coveredCodes.contains("UNKNOWN_STEP"));
        assertTrue(coveredCodes.contains("DUPLICATE_NAME"));
        assertTrue(coveredCodes.contains("DANGEROUS_COMMAND"));
        assertEquals(setOf("error", "warning"), coveredSeverities);
    }

    @Test
    void contractDocumentationContainsPhase0ReviewSurface() throws IOException {
        String contract = readWorkspaceFile("docs/contracts/dsl-1.0-contract.md");
        String review = readWorkspaceFile("docs/contracts/phase-0-review-record.md");

        assertTrue(contract.contains("DSL 1.0"));
        assertTrue(contract.contains("当前支持范围"));
        assertTrue(contract.contains("集成能力"));
        assertTrue(contract.contains("字段路径"));
        assertTrue(contract.contains("warning 与 error"));
        assertTrue(contract.contains("字符串策略"));
        assertTrue(contract.contains("Step 字段说明"));
        assertTrue(contract.contains("outputVariable"));

        assertTrue(review.contains("前端"));
        assertTrue(review.contains("测试"));
        assertTrue(review.contains("冻结结论"));
    }

    private static void assertLegalP0Sample(JsonNode root) {
        assertEquals(DslContract.VERSION, root.path("version").asText());
        JsonNode pipeline = root.path("pipeline");
        assertFalse(pipeline.path("name").asText().trim().isEmpty());
        assertTrue(DslContract.P0_AGENT_TYPES.contains(pipeline.path("agent").path("type").asText()));
        assertTrue(pipeline.path("stages").isArray());
        assertTrue(pipeline.path("stages").size() > 0);

        for (JsonNode parameter : pipeline.path("parameters")) {
            assertTrue(DslContract.P0_PARAMETER_TYPES.contains(parameter.path("type").asText()));
        }
            for (JsonNode environment : pipeline.path("environment")) {
                assertTrue(environment.has("key"));
                assertTrue(environment.has("value") || environment.has("credentialId"));
            }
            for (JsonNode stage : pipeline.path("stages")) {
                assertEquals("normal", stage.path("type").asText());
                assertFalse(stage.has("agent"));
                assertFalse(stage.has("parallelStages"));
                assertTrue(stage.path("steps").isArray());
                assertTrue(stage.path("steps").size() > 0);

            for (JsonNode step : stage.path("steps")) {
                assertTrue(DslContract.P0_STEP_TYPES.contains(step.path("type").asText()));
            }
        }
        Iterator<String> postFields = pipeline.path("post").fieldNames();
        while (postFields.hasNext()) {
            assertTrue(DslContract.P0_POST_CONDITIONS.contains(postFields.next()));
        }
    }

    private static JsonNode readResourceJson(String path) throws IOException {
        InputStream input = DslContractTest.class.getResourceAsStream(path);
        assertTrue(input != null, path);
        try {
            return MAPPER.readTree(input);
        } finally {
            input.close();
        }
    }

    private static String readWorkspaceFile(String path) throws IOException {
        byte[] bytes = Files.readAllBytes(Paths.get(path));
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static Set<String> textSet(JsonNode array) {
        Set<String> values = new HashSet<String>();
        for (JsonNode item : array) {
            values.add(item.asText());
        }
        return values;
    }

    private static Set<String> constSet(JsonNode oneOf, String fieldName) {
        Set<String> values = new HashSet<String>();
        for (JsonNode variant : oneOf) {
            values.add(variant.at("/properties/" + fieldName + "/const").asText());
        }
        return values;
    }

    private static Set<String> fieldNames(JsonNode object) {
        Set<String> values = new HashSet<String>();
        Iterator<String> names = object.fieldNames();
        while (names.hasNext()) {
            values.add(names.next());
        }
        return values;
    }

    private static JsonNode shellStepSchema(JsonNode schema) {
        for (JsonNode variant : schema.at("/definitions/step/oneOf")) {
            if ("shell".equals(variant.at("/properties/type/const").asText())) {
                return variant;
            }
        }
        throw new AssertionError("shell step schema not found");
    }

    private static Set<String> setOf(String... values) {
        Set<String> set = new HashSet<String>();
        for (String value : values) {
            set.add(value);
        }
        return set;
    }
}
