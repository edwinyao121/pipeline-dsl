package com.jerkins.dsl.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jerkins.dsl.model.DslModel;
import com.jerkins.dsl.validation.ValidationResult;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PipelineDslApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void validateReturnsValidTrueForLegalDslWithoutRendering() throws IOException {
        PipelineDslApi api = new PipelineDslApi(
                PipelineDslApi.defaultValidator(),
                PipelineDslApi.defaultModelReader(),
                new PipelineDslApi.JenkinsfileRendering() {
                    public String render(DslModel model) {
                        throw new AssertionError("validate must not render");
                    }
                });

        PipelineDslApiResult result = api.validate(request(readResource("/dsl/samples/minimal-pipeline.json")), "application/json");
        JsonNode body = json(result);

        assertEquals(200, result.getStatusCode());
        assertTrue(body.path("success").asBoolean());
        assertTrue(body.path("valid").asBoolean());
        assertEquals(0, body.path("errors").size());
        assertEquals(0, body.path("warnings").size());
        assertFalse(body.hasNonNull("jenkinsfile"));
    }

    @Test
    void validateReturnsFieldErrorsForInvalidDslWithHttp200() throws IOException {
        String dsl = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"bad\",\"agent\":{\"type\":\"any\"},\"stages\":[{\"name\":\"Build\",\"type\":\"normal\",\"steps\":[{\"type\":\"echo\"}]}]}}";

        PipelineDslApiResult result = new PipelineDslApi().validate(request(dsl), "application/json");
        JsonNode body = json(result);

        assertEquals(200, result.getStatusCode());
        assertTrue(body.path("success").asBoolean());
        assertFalse(body.path("valid").asBoolean());
        assertIssue(body.path("errors"), "pipeline.stages[0].steps[0].message", "REQUIRED", "error");
        assertEquals(0, body.path("warnings").size());
    }

    @Test
    void previewReturnsJenkinsfileForLegalDsl() throws IOException {
        PipelineDslApiResult result = new PipelineDslApi().preview(request(readResource("/dsl/samples/minimal-pipeline.json")), "application/json");
        JsonNode body = json(result);

        assertEquals(200, result.getStatusCode());
        assertTrue(body.path("success").asBoolean());
        assertTrue(body.path("valid").asBoolean());
        assertTrue(body.path("jenkinsfile").asText().startsWith("pipeline {\n"));
        assertEquals(0, body.path("errors").size());
        assertEquals(0, body.path("warnings").size());
    }

    @Test
    void previewDoesNotRenderWhenValidationHasErrors() throws IOException {
        String dsl = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"bad\",\"agent\":{\"type\":\"any\"},\"stages\":[{\"name\":\"Build\",\"type\":\"normal\",\"steps\":[{\"type\":\"unknown\"}]}]}}";

        PipelineDslApiResult result = new PipelineDslApi().preview(request(dsl), "application/json");
        JsonNode body = json(result);

        assertEquals(200, result.getStatusCode());
        assertTrue(body.path("success").asBoolean());
        assertFalse(body.path("valid").asBoolean());
        assertFalse(body.hasNonNull("jenkinsfile"));
        assertIssue(body.path("errors"), "pipeline.stages[0].steps[0].type", "UNKNOWN_STEP", "error");
    }

    @Test
    void previewReturnsJenkinsfileWhenValidationOnlyHasWarnings() throws IOException {
        String dsl = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"preview\",\"agent\":{\"type\":\"any\"},\"stages\":[{\"name\":\"Deploy Production\",\"type\":\"normal\",\"steps\":[{\"type\":\"echo\",\"message\":\"review\"}]}]}}";

        PipelineDslApiResult result = new PipelineDslApi().preview(request(dsl), "application/json");
        JsonNode body = json(result);

        assertEquals(200, result.getStatusCode());
        assertTrue(body.path("success").asBoolean());
        assertTrue(body.path("valid").asBoolean());
        assertTrue(body.hasNonNull("jenkinsfile"));
        assertEquals(0, body.path("errors").size());
        assertIssue(body.path("warnings"), "pipeline.stages[0].name", "BEST_PRACTICE_WARNING", "warning");
    }

    @Test
    void previewSupportsPhase4JavaReleaseSampleEndToEnd() throws IOException {
        PipelineDslApiResult result = new PipelineDslApi().preview(request(readResource("/dsl/samples/java-release-pipeline.json")), "application/json");
        JsonNode body = json(result);

        assertEquals(200, result.getStatusCode());
        assertTrue(body.path("success").asBoolean());
        assertTrue(body.path("valid").asBoolean(), body.path("errors").toString());
        assertTrue(body.path("jenkinsfile").asText().contains("withCredentials([file(credentialsId: 'prod-kubeconfig', variable: 'KUBECONFIG')])"));
        assertEquals(0, body.path("errors").size());
    }

    @Test
    void previewSupportsShellOutputVariableAndBlocksInvalidNames() throws IOException {
        String validDsl = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"shell-output\",\"agent\":{\"type\":\"any\"},\"stages\":["
                + "{\"name\":\"Capture\",\"type\":\"normal\",\"steps\":[{\"type\":\"shell\",\"command\":\"curl -fsSL https://api.example.com/version\",\"outputVariable\":\"APP_VERSION\"}]},"
                + "{\"name\":\"Use\",\"type\":\"normal\",\"steps\":[{\"type\":\"echo\",\"message\":\"version ${env.APP_VERSION}\"}]}"
                + "]}}";
        String invalidDsl = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"shell-output-bad\",\"agent\":{\"type\":\"any\"},\"stages\":["
                + "{\"name\":\"Capture\",\"type\":\"normal\",\"steps\":[{\"type\":\"shell\",\"command\":\"echo bad\",\"outputVariable\":\"app_version\"}]}"
                + "]}}";

        JsonNode valid = json(new PipelineDslApi().preview(request(validDsl), "application/json"));
        JsonNode invalid = json(new PipelineDslApi().preview(request(invalidDsl), "application/json"));

        assertTrue(valid.path("valid").asBoolean(), valid.path("errors").toString());
        assertTrue(valid.path("jenkinsfile").asText().contains("env.APP_VERSION = sh(script: 'curl -fsSL https://api.example.com/version', returnStdout: true).trim()"));
        assertTrue(valid.path("jenkinsfile").asText().contains("echo \"version ${env.APP_VERSION}\""));
        assertFalse(invalid.path("valid").asBoolean());
        assertFalse(invalid.hasNonNull("jenkinsfile"));
        assertIssue(invalid.path("errors"), "pipeline.stages[0].steps[0].outputVariable", "INVALID_VARIABLE_NAME", "error");
    }

    @Test
    void malformedRequestsReturnHttp400WithStableErrorBody() throws IOException {
        assertBadRequest(new PipelineDslApi().validate("", "application/json"), "request.body", "INVALID_REQUEST");
        assertBadRequest(new PipelineDslApi().validate("{", "application/json"), "request.body", "INVALID_JSON");
        assertBadRequest(new PipelineDslApi().validate("{\"pipeline\":{}}", "application/json"), "dsl", "REQUIRED");
        assertBadRequest(new PipelineDslApi().validate(request("{}"), "text/plain"), "request.contentType", "UNSUPPORTED_CONTENT_TYPE");
    }

    @Test
    void requestLimitsReturnHttp400BeforeValidationOrRendering() throws IOException {
        String tooLarge = "{\"dsl\":\"" + repeat("x", PipelineDslApi.MAX_REQUEST_BYTES) + "\"}";
        assertBadRequest(new PipelineDslApi().validate(tooLarge, "application/json"), "request.body", "REQUEST_TOO_LARGE");

        assertBadRequest(new PipelineDslApi().validate(request(dslWithStageCount(51)), "application/json"),
                "pipeline.stages", "REQUEST_LIMIT_EXCEEDED");
        assertBadRequest(new PipelineDslApi().preview(request(dslWithStepCount(21)), "application/json"),
                "pipeline.stages[0].steps", "REQUEST_LIMIT_EXCEEDED");
    }

    @Test
    void unexpectedValidationAndRenderingExceptionsReturnHttp500() throws IOException {
        PipelineDslApi validationFails = new PipelineDslApi(
                new PipelineDslApi.DslValidation() {
                    public ValidationResult validate(JsonNode dsl) {
                        throw new IllegalStateException("validation unavailable");
                    }
                },
                PipelineDslApi.defaultModelReader(),
                PipelineDslApi.defaultRenderer());

        PipelineDslApiResult validateResult = validationFails.validate(request(readResource("/dsl/samples/minimal-pipeline.json")), "application/json");
        assertServerError(validateResult);

        PipelineDslApi renderingFails = new PipelineDslApi(
                PipelineDslApi.defaultValidator(),
                PipelineDslApi.defaultModelReader(),
                new PipelineDslApi.JenkinsfileRendering() {
                    public String render(DslModel model) {
                        throw new IllegalStateException("render unavailable");
                    }
                });

        PipelineDslApiResult previewResult = renderingFails.preview(request(readResource("/dsl/samples/minimal-pipeline.json")), "application/json");
        assertServerError(previewResult);
    }

    @Test
    void jdkHttpServerExposesValidateAndPreviewEndpoints() throws Exception {
        PipelineDslHttpServer server = PipelineDslHttpServer.create(0, new PipelineDslApi());
        server.start();
        try {
            JsonNode validate = post(server, "/api/pipeline-dsl/validate", request(readResource("/dsl/samples/minimal-pipeline.json")));
            JsonNode preview = post(server, "/api/pipeline-dsl/preview", request(readResource("/dsl/samples/minimal-pipeline.json")));

            assertTrue(validate.path("valid").asBoolean());
            assertTrue(preview.hasNonNull("jenkinsfile"));
        } finally {
            server.stop();
        }
    }

    @Test
    void apiDocumentationDescribesPhase3AndPhase4Contracts() throws IOException {
        String docs = readWorkspaceFile("docs/contracts/phase-3-api-rules.md");
        String phase4 = readWorkspaceFile("docs/contracts/phase-4-p1-extension-rules.md");

        assertTrue(docs.contains("POST /api/pipeline-dsl/validate"));
        assertTrue(docs.contains("POST /api/pipeline-dsl/preview"));
        assertTrue(docs.contains("Content-Type: application/json"));
        assertTrue(docs.contains("1 MB"));
        assertTrue(docs.contains("50"));
        assertTrue(docs.contains("20"));
        assertTrue(docs.contains("validate"));
        assertTrue(docs.contains("preview"));

        assertTrue(phase4.contains("credentialId"));
        assertTrue(phase4.contains("when"));
        assertTrue(phase4.contains("dockerPush"));
        assertTrue(phase4.contains("k8sDeploy"));
        assertTrue(phase4.contains("PROD_DEPLOY_REQUIRES_APPROVAL"));
    }

    private static void assertBadRequest(PipelineDslApiResult result, String path, String code) throws IOException {
        JsonNode body = json(result);
        assertEquals(400, result.getStatusCode());
        assertFalse(body.path("success").asBoolean());
        assertFalse(body.path("valid").asBoolean());
        assertIssue(body.path("errors"), path, code, "error");
        assertEquals(0, body.path("warnings").size());
        assertFalse(body.hasNonNull("jenkinsfile"));
    }

    private static void assertServerError(PipelineDslApiResult result) throws IOException {
        JsonNode body = json(result);
        assertEquals(500, result.getStatusCode());
        assertFalse(body.path("success").asBoolean());
        assertFalse(body.path("valid").asBoolean());
        assertIssue(body.path("errors"), "server", "INTERNAL_ERROR", "error");
    }

    private static void assertIssue(JsonNode issues, String path, String code, String severity) {
        for (JsonNode issue : issues) {
            if (path.equals(issue.path("path").asText())
                    && code.equals(issue.path("code").asText())
                    && severity.equals(issue.path("severity").asText())) {
                return;
            }
        }
        throw new AssertionError("Missing issue " + path + " " + code + " " + severity + " in " + issues);
    }

    private static JsonNode post(PipelineDslHttpServer server, String path, String body) throws IOException {
        URL url = new URL("http://127.0.0.1:" + server.getPort() + path);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod("POST");
        connection.setRequestProperty("Content-Type", "application/json");
        connection.setDoOutput(true);
        connection.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
        assertEquals(200, connection.getResponseCode());
        return MAPPER.readTree(connection.getInputStream());
    }

    private static JsonNode json(PipelineDslApiResult result) throws IOException {
        return MAPPER.readTree(result.getBody());
    }

    private static String request(String dslJson) {
        return "{\"dsl\":" + dslJson + "}";
    }

    private static String dslWithStageCount(int count) {
        StringBuilder stages = new StringBuilder("[");
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                stages.append(",");
            }
            stages.append("{\"name\":\"Stage ").append(i).append("\",\"type\":\"normal\",\"steps\":[{\"type\":\"echo\",\"message\":\"hi\"}]}");
        }
        stages.append("]");
        return "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"many-stages\",\"agent\":{\"type\":\"any\"},\"stages\":" + stages + "}}";
    }

    private static String dslWithStepCount(int count) {
        StringBuilder steps = new StringBuilder("[");
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                steps.append(",");
            }
            steps.append("{\"type\":\"echo\",\"message\":\"hi\"}");
        }
        steps.append("]");
        return "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"many-steps\",\"agent\":{\"type\":\"any\"},\"stages\":[{\"name\":\"Build\",\"type\":\"normal\",\"steps\":" + steps + "}]}}";
    }

    private static String repeat(String value, int count) {
        StringBuilder builder = new StringBuilder(value.length() * count);
        for (int i = 0; i < count; i++) {
            builder.append(value);
        }
        return builder.toString();
    }

    private static String readResource(String path) throws IOException {
        InputStream input = PipelineDslApiTest.class.getResourceAsStream(path);
        assertNotNull(input, path);
        try {
            byte[] bytes = new byte[input.available()];
            int count = input.read(bytes);
            return new String(bytes, 0, count, "UTF-8");
        } finally {
            input.close();
        }
    }

    private static String readWorkspaceFile(String path) throws IOException {
        byte[] bytes = Files.readAllBytes(Paths.get(path));
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
