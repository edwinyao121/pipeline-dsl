package com.jerkins.dsl.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Phase5PipelineDslApiTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void saveReadAndPreviewSavedDslKeepAuditVersionAndJenkinsfile() throws IOException {
        PipelineDslApi api = phase5Api(new AllowAllPermissionChecker(), new SuccessfulJenkinsClient());

        PipelineDslApiResult save = api.save(saveRequest("pipe-1", "alice", validDsl()), "application/json");
        JsonNode saved = json(save);
        PipelineDslApiResult read = api.read("pipe-1", "alice");
        JsonNode opened = json(read);
        PipelineDslApiResult preview = api.previewSaved("pipe-1", "alice");
        JsonNode previewed = json(preview);

        assertEquals(200, save.getStatusCode());
        assertTrue(saved.path("success").asBoolean());
        assertEquals("pipe-1", saved.path("record").path("id").asText());
        assertEquals("alice", saved.path("record").path("createdBy").asText());
        assertEquals("alice", saved.path("record").path("updatedBy").asText());
        assertEquals("1.0", saved.path("record").path("dslVersion").asText());
        assertTrue(saved.path("record").path("jenkinsfile").asText().contains("parallel {"));
        assertEquals("PASSED", saved.path("record").path("syntaxStatus").asText());

        assertEquals(200, read.getStatusCode());
        assertEquals("pipe-1", opened.path("record").path("id").asText());
        assertFalse(opened.path("record").path("migration").path("migrated").asBoolean());

        assertEquals(200, preview.getStatusCode());
        assertTrue(previewed.path("valid").asBoolean());
        assertTrue(previewed.path("jenkinsfile").asText().contains("stage('Linux')"));
    }

    @Test
    void runRevalidatesStoredDslChecksExecutePermissionAndReturnsQueueIdentifiers() throws IOException {
        RecordingJenkinsClient jenkins = new RecordingJenkinsClient();
        PipelineDslApi api = phase5Api(new AllowAllPermissionChecker(), jenkins);
        api.save(saveRequest("pipe-run", "alice", validDsl()), "application/json");

        PipelineDslApiResult run = api.run(runRequest("pipe-run", "alice"), "application/json");
        JsonNode body = json(run);

        assertEquals(200, run.getStatusCode());
        assertTrue(body.path("success").asBoolean());
        assertEquals("queue-42", body.path("execution").path("queueId").asText());
        assertEquals("build-7", body.path("execution").path("buildId").asText());
        assertEquals(1, jenkins.submissions);
    }

    @Test
    void permissionsBlockSensitiveResourcesAndExecution() throws IOException {
        PipelineDslApi api = phase5Api(new DenyingPermissionChecker("docker-token", "linux", "prod-kubeconfig", true),
                new SuccessfulJenkinsClient());

        JsonNode save = json(api.save(saveRequest("blocked", "alice", validDsl()), "application/json"));

        assertFalse(save.path("valid").asBoolean());
        assertIssue(save.path("errors"), "pipeline.environment[0].credentialId", "PERMISSION_DENIED");
        assertIssue(save.path("errors"), "pipeline.stages[0].parallelStages[0].agent.label", "PERMISSION_DENIED");
        assertIssue(save.path("errors"), "pipeline.stages[2].steps[0].kubeConfigId", "PERMISSION_DENIED");

        PipelineDslApi runApi = phase5Api(new DenyingPermissionChecker(null, null, null, false),
                new SuccessfulJenkinsClient());
        runApi.save(saveRequest("run-blocked", "alice", validDsl()), "application/json");
        JsonNode run = json(runApi.run(runRequest("run-blocked", "alice"), "application/json"));

        assertFalse(run.path("success").asBoolean());
        assertIssue(run.path("errors"), "execution", "PERMISSION_DENIED");
    }

    @Test
    void oldSavedDslIsMigratedOnReadWithoutDestroyingOriginal() throws IOException {
        PipelineDslApi api = phase5Api(new AllowAllPermissionChecker(), new SuccessfulJenkinsClient());
        api.saveRaw("legacy", "alice", "{\"version\":\"0.9\",\"pipeline\":{\"name\":\"legacy\",\"agent\":\"any\",\"stages\":[{\"name\":\"Build\",\"steps\":[{\"type\":\"echo\",\"message\":\"hi\"}]}]}}");

        JsonNode read = json(api.read("legacy", "alice"));

        assertTrue(read.path("record").path("migration").path("migrated").asBoolean());
        assertEquals("0.9", read.path("record").path("migration").path("fromVersion").asText());
        assertEquals("1.0", read.path("record").path("dslVersion").asText());
        assertEquals("0.9", read.path("record").path("originalDsl").path("version").asText());
        assertEquals("any", read.path("record").path("dsl").path("pipeline").path("agent").path("type").asText());
    }

    @Test
    void jenkinsExternalValidationUsesDifferentPreviewSaveAndRunPolicies() throws IOException {
        PipelineDslApi previewApi = phase5Api(new AllowAllPermissionChecker(),
                new FailingJenkinsClient(JenkinsClientException.Code.TIMEOUT));
        JsonNode preview = json(previewApi.preview(previewRequest(validDsl()), "application/json"));
        assertTrue(preview.path("valid").asBoolean());
        assertIssue(preview.path("warnings"), "jenkins.syntax", "JENKINS_VALIDATION_TIMEOUT");
        assertTrue(preview.hasNonNull("jenkinsfile"));

        PipelineDslApi saveApi = phase5Api(new AllowAllPermissionChecker(),
                new FailingJenkinsClient(JenkinsClientException.Code.INVALID_SYNTAX));
        JsonNode save = json(saveApi.save(saveRequest("syntax-failed", "alice", validDsl()), "application/json"));
        assertTrue(save.path("success").asBoolean());
        assertEquals("FAILED", save.path("record").path("syntaxStatus").asText());

        PipelineDslApi runApi = phase5Api(new AllowAllPermissionChecker(),
                new FailingJenkinsClient(JenkinsClientException.Code.UNAVAILABLE));
        runApi.save(saveRequest("run-fails", "alice", validDsl()), "application/json");
        JsonNode run = json(runApi.run(runRequest("run-fails", "alice"), "application/json"));
        assertFalse(run.path("success").asBoolean());
        assertIssue(run.path("errors"), "jenkins", "JENKINS_UNAVAILABLE");
    }

    @Test
    void apiDocumentationDescribesPhase5Contracts() throws IOException {
        String docs = new String(java.nio.file.Files.readAllBytes(
                java.nio.file.Paths.get("docs/contracts/phase-5-p2-integration-rules.md")), "UTF-8");

        assertTrue(docs.contains("parallelStages"));
        assertTrue(docs.contains("stage-level agent"));
        assertTrue(docs.contains("POST /api/pipeline-dsl/save"));
        assertTrue(docs.contains("POST /api/pipeline-dsl/run"));
        assertTrue(docs.contains("version migration"));
        assertTrue(docs.contains("Jenkins syntax validation"));
    }

    private static PipelineDslApi phase5Api(PermissionChecker permissions, JenkinsClient jenkins) {
        return PipelineDslApi.phase5(new InMemoryDslStore(), permissions, jenkins);
    }

    private static String previewRequest(String dsl) {
        return "{\"dsl\":" + dsl + "}";
    }

    private static String saveRequest(String id, String user, String dsl) {
        return "{\"id\":\"" + id + "\",\"user\":\"" + user + "\",\"dsl\":" + dsl + "}";
    }

    private static String runRequest(String id, String user) {
        return "{\"id\":\"" + id + "\",\"user\":\"" + user + "\"}";
    }

    private static String validDsl() {
        return "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"phase5\",\"agent\":{\"type\":\"none\"},"
                + "\"environment\":[{\"key\":\"DOCKER_TOKEN\",\"credentialId\":\"docker-token\"}],"
                + "\"stages\":["
                + "{\"name\":\"Build Matrix\",\"type\":\"parallel\",\"parallelStages\":["
                + "{\"name\":\"Linux\",\"type\":\"normal\",\"agent\":{\"type\":\"label\",\"label\":\"linux\"},\"steps\":[{\"type\":\"echo\",\"message\":\"linux\"}]},"
                + "{\"name\":\"Windows\",\"type\":\"normal\",\"agent\":{\"type\":\"label\",\"label\":\"windows\"},\"steps\":[{\"type\":\"bat\",\"command\":\"gradlew.bat test\"}]}"
                + "]},"
                + "{\"name\":\"Approve\",\"type\":\"normal\",\"agent\":{\"type\":\"label\",\"label\":\"linux\"},\"steps\":[{\"type\":\"manualApproval\",\"message\":\"Approve?\"}]},"
                + "{\"name\":\"Deploy\",\"type\":\"normal\",\"agent\":{\"type\":\"label\",\"label\":\"linux\"},\"steps\":[{\"type\":\"k8sDeploy\",\"kubeConfigId\":\"prod-kubeconfig\",\"namespace\":\"app\",\"manifest\":\"k8s/deploy.yaml\",\"deployTarget\":\"prod\"}]}"
                + "]}}";
    }

    private static JsonNode json(PipelineDslApiResult result) throws IOException {
        return MAPPER.readTree(result.getBody());
    }

    private static void assertIssue(JsonNode issues, String path, String code) {
        for (JsonNode issue : issues) {
            if (path.equals(issue.path("path").asText()) && code.equals(issue.path("code").asText())) {
                return;
            }
        }
        throw new AssertionError("Missing issue " + path + " " + code + " in " + issues);
    }

    private static final class AllowAllPermissionChecker implements PermissionChecker {
        public boolean canUseCredential(String user, String credentialId) {
            return true;
        }

        public boolean canUseAgentLabel(String user, String label) {
            return true;
        }

        public boolean canUseKubeConfig(String user, String kubeConfigId) {
            return true;
        }

        public boolean canExecute(String user, DslRecord record) {
            return true;
        }
    }

    private static final class DenyingPermissionChecker implements PermissionChecker {
        private final String credentialId;
        private final String agentLabel;
        private final String kubeConfigId;
        private final boolean execute;

        private DenyingPermissionChecker(String credentialId, String agentLabel, String kubeConfigId, boolean execute) {
            this.credentialId = credentialId;
            this.agentLabel = agentLabel;
            this.kubeConfigId = kubeConfigId;
            this.execute = execute;
        }

        public boolean canUseCredential(String user, String credentialId) {
            return !credentialId.equals(this.credentialId);
        }

        public boolean canUseAgentLabel(String user, String label) {
            return !label.equals(agentLabel);
        }

        public boolean canUseKubeConfig(String user, String kubeConfigId) {
            return !kubeConfigId.equals(this.kubeConfigId);
        }

        public boolean canExecute(String user, DslRecord record) {
            return execute;
        }
    }

    private static class SuccessfulJenkinsClient implements JenkinsClient {
        public JenkinsSyntaxResult validateDeclarativePipeline(String jenkinsfile) {
            return JenkinsSyntaxResult.passed();
        }

        public JenkinsExecution submit(String jenkinsfile) {
            return new JenkinsExecution("queue-42", "build-7");
        }
    }

    private static final class RecordingJenkinsClient extends SuccessfulJenkinsClient {
        private int submissions;

        public JenkinsExecution submit(String jenkinsfile) {
            submissions++;
            return super.submit(jenkinsfile);
        }
    }

    private static final class FailingJenkinsClient implements JenkinsClient {
        private final JenkinsClientException.Code code;

        private FailingJenkinsClient(JenkinsClientException.Code code) {
            this.code = code;
        }

        public JenkinsSyntaxResult validateDeclarativePipeline(String jenkinsfile) {
            if (code == JenkinsClientException.Code.INVALID_SYNTAX) {
                return JenkinsSyntaxResult.failed(Arrays.asList("line 3: invalid declarative syntax"));
            }
            throw new JenkinsClientException(code, "jenkins failed");
        }

        public JenkinsExecution submit(String jenkinsfile) {
            throw new AssertionError("run must not submit when syntax validation fails");
        }
    }
}
