package com.jerkins.dsl.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jerkins.dsl.contract.DslContract;
import com.jerkins.dsl.model.DslModel;
import com.jerkins.dsl.model.DslParseResult;
import com.jerkins.dsl.model.DslParser;
import com.jerkins.dsl.render.JenkinsfileRenderer;
import com.jerkins.dsl.validation.DslValidator;
import com.jerkins.dsl.validation.ValidationIssue;
import com.jerkins.dsl.validation.ValidationResult;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class PipelineDslApi {
    public static final int MAX_REQUEST_BYTES = 1024 * 1024;
    public static final int MAX_STAGE_COUNT = 50;
    public static final int MAX_STAGE_STEP_COUNT = 20;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final DslValidation validator;
    private final DslModelReader modelReader;
    private final JenkinsfileRendering renderer;
    private final DslStore store;
    private final PermissionChecker permissions;
    private final JenkinsClient jenkins;
    private final boolean externalJenkinsValidation;

    public PipelineDslApi() {
        this(defaultValidator(), defaultModelReader(), defaultRenderer(),
                new InMemoryDslStore(), allowAllPermissions(), noopJenkins(), false);
    }

    public PipelineDslApi(DslValidation validator, DslModelReader modelReader, JenkinsfileRendering renderer) {
        this(validator, modelReader, renderer, null, allowAllPermissions(), noopJenkins(), false);
    }

    private PipelineDslApi(DslValidation validator, DslModelReader modelReader, JenkinsfileRendering renderer,
            DslStore store, PermissionChecker permissions, JenkinsClient jenkins, boolean externalJenkinsValidation) {
        this.validator = validator;
        this.modelReader = modelReader;
        this.renderer = renderer;
        this.store = store;
        this.permissions = permissions;
        this.jenkins = jenkins;
        this.externalJenkinsValidation = externalJenkinsValidation;
    }

    public static PipelineDslApi phase5(DslStore store, PermissionChecker permissions, JenkinsClient jenkins) {
        return new PipelineDslApi(defaultValidator(), defaultModelReader(), defaultRenderer(),
                store, permissions, jenkins, true);
    }

    public PipelineDslApiResult validate(String requestBody, String contentType) {
        RequestParseResult parsed = parseRequest(requestBody, contentType);
        if (parsed.result != null) {
            return parsed.result;
        }
        try {
            ValidationResult validation = validator.validate(parsed.dsl);
            return ok(validation, null);
        } catch (RuntimeException e) {
            return serverError();
        }
    }

    public PipelineDslApiResult preview(String requestBody, String contentType) {
        RequestParseResult parsed = parseRequest(requestBody, contentType);
        if (parsed.result != null) {
            return parsed.result;
        }
        try {
            ValidationResult validation = validator.validate(parsed.dsl);
            if (!validation.isValid()) {
                return ok(validation, null);
            }
            DslModel model = modelReader.read(parsed.dsl);
            String jenkinsfile = renderer.render(model);
            if (externalJenkinsValidation) {
                JenkinsSyntaxOutcome syntax = validateJenkinsSyntax(jenkinsfile);
                if ("FAILED".equals(syntax.status)) {
                    validation.addError("jenkins.syntax", "JENKINS_VALIDATION_FAILED", syntax.message);
                } else if ("TIMEOUT".equals(syntax.status) || "AUTH_FAILED".equals(syntax.status)
                        || "UNAVAILABLE".equals(syntax.status)) {
                    validation.addWarning("jenkins.syntax", jenkinsIssueCode(syntax.status), syntax.message);
                }
            }
            return ok(validation, jenkinsfile);
        } catch (RuntimeException e) {
            return serverError();
        }
    }

    public PipelineDslApiResult save(String requestBody, String contentType) {
        RequestParseResult parsed = parseRequest(requestBody, contentType, true);
        if (parsed.result != null) {
            return parsed.result;
        }
        try {
            ValidationResult validation = validator.validate(parsed.dsl);
            validatePermissions(parsed.dsl, parsed.user, validation);
            DslRecord existing = store.find(parsed.id);
            String now = Instant.now().toString();
            String jenkinsfile = null;
            String syntaxStatus = "NOT_RUN";
            if (validation.isValid()) {
                DslModel model = modelReader.read(parsed.dsl);
                jenkinsfile = renderer.render(model);
                JenkinsSyntaxOutcome syntax = validateJenkinsSyntax(jenkinsfile);
                syntaxStatus = saveSyntaxStatus(syntax.status);
            }
            DslRecord record = new DslRecord(parsed.id, parsed.dsl.deepCopy(), null, jenkinsfile,
                    parsed.dsl.path("version").asText(), existing == null ? parsed.user : existing.getCreatedBy(),
                    parsed.user, existing == null ? now : existing.getCreatedAt(), now, syntaxStatus, false, null);
            store.save(record);
            return resultWithRecord(200, true, validation.isValid(), validation.getErrors(),
                    validation.getWarnings(), jenkinsfile, record, null);
        } catch (RuntimeException e) {
            return serverError();
        }
    }

    public PipelineDslApiResult read(String id, String user) {
        DslRecord record = store.find(id);
        if (record == null) {
            return resultWithRecord(404, false, false, singleIssue("id", "NOT_FOUND", "saved DSL was not found."),
                    new ArrayList<ValidationIssue>(), null, null, null);
        }
        try {
            DslRecord migrated = migrateIfNeeded(record, user);
            if (migrated != record) {
                store.save(migrated);
            }
            return resultWithRecord(200, true, true, new ArrayList<ValidationIssue>(),
                    new ArrayList<ValidationIssue>(), migrated.getJenkinsfile(), migrated, null);
        } catch (RuntimeException e) {
            return resultWithRecord(200, false, false, singleIssue("version", "UNSUPPORTED_VERSION",
                    e.getMessage()), new ArrayList<ValidationIssue>(), null, record, null);
        }
    }

    public PipelineDslApiResult previewSaved(String id, String user) {
        DslRecord record = store.find(id);
        if (record == null) {
            return resultWithRecord(404, false, false, singleIssue("id", "NOT_FOUND", "saved DSL was not found."),
                    new ArrayList<ValidationIssue>(), null, null, null);
        }
        DslRecord migrated = migrateIfNeeded(record, user);
        if (migrated != record) {
            store.save(migrated);
        }
        ValidationResult validation = validator.validate(migrated.getDsl());
        validatePermissions(migrated.getDsl(), user, validation);
        if (!validation.isValid()) {
            return ok(validation, null);
        }
        DslModel model = modelReader.read(migrated.getDsl());
        String jenkinsfile = renderer.render(model);
        return ok(validation, jenkinsfile);
    }

    public PipelineDslApiResult run(String requestBody, String contentType) {
        RequestParseResult parsed = parseRunRequest(requestBody, contentType);
        if (parsed.result != null) {
            return parsed.result;
        }
        DslRecord record = store.find(parsed.id);
        if (record == null) {
            return resultWithExecution(404, false, false, singleIssue("id", "NOT_FOUND", "saved DSL was not found."),
                    new ArrayList<ValidationIssue>(), null);
        }
        record = migrateIfNeeded(record, parsed.user);
        ValidationResult validation = validator.validate(record.getDsl());
        validatePermissions(record.getDsl(), parsed.user, validation);
        if (!permissions.canExecute(parsed.user, record)) {
            validation.addError("execution", "PERMISSION_DENIED", "user cannot execute this DSL.");
        }
        if (!validation.isValid()) {
            return resultWithExecution(200, false, false, validation.getErrors(), validation.getWarnings(), null);
        }
        String jenkinsfile = renderer.render(modelReader.read(record.getDsl()));
        JenkinsSyntaxOutcome syntax = validateJenkinsSyntax(jenkinsfile);
        if (!"PASSED".equals(syntax.status)) {
            return resultWithExecution(200, false, false,
                    singleIssue("jenkins", jenkinsIssueCode(syntax.status), syntax.message),
                    validation.getWarnings(), null);
        }
        try {
            JenkinsExecution execution = jenkins.submit(jenkinsfile);
            return resultWithExecution(200, true, true, validation.getErrors(), validation.getWarnings(), execution);
        } catch (JenkinsClientException e) {
            return resultWithExecution(200, false, false,
                    singleIssue("jenkins", jenkinsIssueCode(statusFor(e)), e.getMessage()),
                    validation.getWarnings(), null);
        }
    }

    public void saveRaw(String id, String user, String dslJson) {
        try {
            JsonNode dsl = MAPPER.readTree(dslJson);
            String now = Instant.now().toString();
            store.save(new DslRecord(id, dsl, null, null, dsl.path("version").asText(), user, user,
                    now, now, "NOT_RUN", false, null));
        } catch (IOException e) {
            throw new IllegalArgumentException("raw DSL must be valid JSON", e);
        }
    }

    public static DslValidation defaultValidator() {
        return new DslValidation() {
            public ValidationResult validate(JsonNode dsl) {
                return new DslValidator().validate(dsl);
            }
        };
    }

    public static DslModelReader defaultModelReader() {
        return new DslModelReader() {
            public DslModel read(JsonNode dsl) {
                try {
                    DslParseResult parsed = new DslParser().parse(MAPPER.writeValueAsString(dsl));
                    if (parsed.getModel() == null) {
                        throw new IllegalStateException("validated DSL could not be converted to model");
                    }
                    return parsed.getModel();
                } catch (IOException e) {
                    throw new IllegalStateException("validated DSL could not be serialized", e);
                }
            }
        };
    }

    public static JenkinsfileRendering defaultRenderer() {
        return new JenkinsfileRendering() {
            public String render(DslModel model) {
                return new JenkinsfileRenderer().render(model);
            }
        };
    }

    private RequestParseResult parseRequest(String requestBody, String contentType) {
        return parseRequest(requestBody, contentType, false);
    }

    private RequestParseResult parseRequest(String requestBody, String contentType, boolean includeSaveFields) {
        if (!isJsonContentType(contentType)) {
            return RequestParseResult.error(badRequest("request.contentType", "UNSUPPORTED_CONTENT_TYPE",
                    "Content-Type must be application/json."));
        }
        if (requestBody == null || requestBody.trim().isEmpty()) {
            return RequestParseResult.error(badRequest("request.body", "INVALID_REQUEST", "Request body is required."));
        }
        if (requestBody.getBytes(StandardCharsets.UTF_8).length > MAX_REQUEST_BYTES) {
            return RequestParseResult.error(badRequest("request.body", "REQUEST_TOO_LARGE",
                    "Request body must not exceed 1 MB."));
        }

        JsonNode root;
        try {
            root = MAPPER.readTree(requestBody);
        } catch (IOException e) {
            return RequestParseResult.error(badRequest("request.body", "INVALID_JSON",
                    "Request body must be valid JSON."));
        }
        if (root == null || !root.isObject()) {
            return RequestParseResult.error(badRequest("request.body", "INVALID_REQUEST",
                    "Request body must be a JSON object."));
        }
        String id = null;
        String user = null;
        if (includeSaveFields) {
            if (!requireRequestText(root, "id")) {
                return RequestParseResult.error(badRequest("id", "REQUIRED", "id is required."));
            }
            if (!requireRequestText(root, "user")) {
                return RequestParseResult.error(badRequest("user", "REQUIRED", "user is required."));
            }
            id = root.get("id").asText();
            user = root.get("user").asText();
        }
        if (!root.has("dsl") || root.get("dsl").isNull()) {
            return RequestParseResult.error(badRequest("dsl", "REQUIRED", "dsl is required."));
        }
        JsonNode dsl = root.get("dsl");
        if (!dsl.isObject()) {
            return RequestParseResult.error(badRequest("dsl", "INVALID_TYPE", "dsl must be a JSON object."));
        }

        PipelineDslApiResult limitResult = validateLimits(dsl);
        if (limitResult != null) {
            return RequestParseResult.error(limitResult);
        }
        return RequestParseResult.success(dsl, id, user);
    }

    private RequestParseResult parseRunRequest(String requestBody, String contentType) {
        if (!isJsonContentType(contentType)) {
            return RequestParseResult.error(badRequest("request.contentType", "UNSUPPORTED_CONTENT_TYPE",
                    "Content-Type must be application/json."));
        }
        if (requestBody == null || requestBody.trim().isEmpty()) {
            return RequestParseResult.error(badRequest("request.body", "INVALID_REQUEST", "Request body is required."));
        }
        JsonNode root;
        try {
            root = MAPPER.readTree(requestBody);
        } catch (IOException e) {
            return RequestParseResult.error(badRequest("request.body", "INVALID_JSON",
                    "Request body must be valid JSON."));
        }
        if (!requireRequestText(root, "id")) {
            return RequestParseResult.error(badRequest("id", "REQUIRED", "id is required."));
        }
        if (!requireRequestText(root, "user")) {
            return RequestParseResult.error(badRequest("user", "REQUIRED", "user is required."));
        }
        return RequestParseResult.success(null, root.get("id").asText(), root.get("user").asText());
    }

    private PipelineDslApiResult validateLimits(JsonNode dsl) {
        JsonNode stages = dsl.path("pipeline").path("stages");
        if (stages.isArray() && stages.size() > MAX_STAGE_COUNT) {
            return badRequest("pipeline.stages", "REQUEST_LIMIT_EXCEEDED",
                    "pipeline.stages must contain at most 50 stages.");
        }
        if (stages.isArray()) {
            for (int i = 0; i < stages.size(); i++) {
                JsonNode steps = stages.get(i).path("steps");
                if (steps.isArray() && steps.size() > MAX_STAGE_STEP_COUNT) {
                    return badRequest("pipeline.stages[" + i + "].steps", "REQUEST_LIMIT_EXCEEDED",
                            "stage steps must contain at most 20 steps.");
                }
            }
        }
        return null;
    }

    private static boolean isJsonContentType(String contentType) {
        if (contentType == null) {
            return false;
        }
        String normalized = contentType.toLowerCase();
        return normalized.equals("application/json") || normalized.startsWith("application/json;");
    }

    private PipelineDslApiResult ok(ValidationResult validation, String jenkinsfile) {
        return result(200, true, validation.isValid(), validation.getErrors(), validation.getWarnings(), jenkinsfile);
    }

    private PipelineDslApiResult badRequest(String path, String code, String message) {
        return result(400, false, false, singleIssue(path, code, message), new ArrayList<ValidationIssue>(), null);
    }

    private PipelineDslApiResult serverError() {
        return result(500, false, false, singleIssue("server", "INTERNAL_ERROR",
                "An internal server error occurred."), new ArrayList<ValidationIssue>(), null);
    }

    private PipelineDslApiResult result(int statusCode, boolean success, boolean valid,
                                       List<ValidationIssue> errors, List<ValidationIssue> warnings,
                                       String jenkinsfile) {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("success", success);
        body.put("valid", valid);
        body.put("errors", errors);
        body.put("warnings", warnings);
        body.put("jenkinsfile", jenkinsfile);
        try {
            return new PipelineDslApiResult(statusCode, MAPPER.writeValueAsString(body));
        } catch (IOException e) {
            return new PipelineDslApiResult(500,
                    "{\"success\":false,\"valid\":false,\"errors\":[{\"path\":\"server\",\"code\":\"INTERNAL_ERROR\",\"message\":\"An internal server error occurred.\",\"severity\":\"error\"}],\"warnings\":[],\"jenkinsfile\":null}");
        }
    }

    private PipelineDslApiResult resultWithRecord(int statusCode, boolean success, boolean valid,
            List<ValidationIssue> errors, List<ValidationIssue> warnings, String jenkinsfile,
            DslRecord record, JenkinsExecution execution) {
        Map<String, Object> body = baseBody(success, valid, errors, warnings, jenkinsfile);
        body.put("record", record == null ? null : recordBody(record));
        body.put("execution", execution == null ? null : executionBody(execution));
        return jsonResult(statusCode, body);
    }

    private PipelineDslApiResult resultWithExecution(int statusCode, boolean success, boolean valid,
            List<ValidationIssue> errors, List<ValidationIssue> warnings, JenkinsExecution execution) {
        Map<String, Object> body = baseBody(success, valid, errors, warnings, null);
        body.put("execution", execution == null ? null : executionBody(execution));
        return jsonResult(statusCode, body);
    }

    private Map<String, Object> baseBody(boolean success, boolean valid, List<ValidationIssue> errors,
            List<ValidationIssue> warnings, String jenkinsfile) {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("success", success);
        body.put("valid", valid);
        body.put("errors", errors);
        body.put("warnings", warnings);
        body.put("jenkinsfile", jenkinsfile);
        return body;
    }

    private PipelineDslApiResult jsonResult(int statusCode, Map<String, Object> body) {
        try {
            return new PipelineDslApiResult(statusCode, MAPPER.writeValueAsString(body));
        } catch (IOException e) {
            return serverError();
        }
    }

    private Map<String, Object> recordBody(DslRecord record) {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("id", record.getId());
        body.put("dsl", record.getDsl());
        body.put("originalDsl", record.getOriginalDsl());
        body.put("jenkinsfile", record.getJenkinsfile());
        body.put("dslVersion", record.getDslVersion());
        body.put("createdBy", record.getCreatedBy());
        body.put("updatedBy", record.getUpdatedBy());
        body.put("createdAt", record.getCreatedAt());
        body.put("updatedAt", record.getUpdatedAt());
        body.put("syntaxStatus", record.getSyntaxStatus());
        Map<String, Object> migration = new LinkedHashMap<String, Object>();
        migration.put("migrated", record.isMigrated());
        migration.put("fromVersion", record.getMigratedFromVersion());
        body.put("migration", migration);
        return body;
    }

    private Map<String, Object> executionBody(JenkinsExecution execution) {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("queueId", execution.getQueueId());
        body.put("buildId", execution.getBuildId());
        return body;
    }

    private List<ValidationIssue> singleIssue(String path, String code, String message) {
        List<ValidationIssue> issues = new ArrayList<ValidationIssue>();
        issues.add(new ValidationIssue(path, code, message, "error"));
        return issues;
    }

    private void validatePermissions(JsonNode dsl, String user, ValidationResult validation) {
        for (int i = 0; i < dsl.path("pipeline").path("environment").size(); i++) {
            JsonNode item = dsl.path("pipeline").path("environment").get(i);
            if (item.has("credentialId") && item.get("credentialId").isTextual()
                    && !permissions.canUseCredential(user, item.get("credentialId").asText())) {
                validation.addError("pipeline.environment[" + i + "].credentialId", "PERMISSION_DENIED",
                        "user cannot use credentialId.");
            }
        }
        validateStagePermissions(dsl.path("pipeline").path("stages"), "pipeline.stages", user, validation);
    }

    private void validateStagePermissions(JsonNode stages, String path, String user, ValidationResult validation) {
        for (int i = 0; i < stages.size(); i++) {
            JsonNode stage = stages.get(i);
            String stagePath = path + "[" + i + "]";
            JsonNode agent = stage.path("agent");
            if (agent.isObject() && "label".equals(agent.path("type").asText())
                    && !permissions.canUseAgentLabel(user, agent.path("label").asText())) {
                validation.addError(stagePath + ".agent.label", "PERMISSION_DENIED", "user cannot use agent label.");
            }
            for (int s = 0; s < stage.path("steps").size(); s++) {
                JsonNode step = stage.path("steps").get(s);
                if (step.has("credentialId") && step.get("credentialId").isTextual()
                        && !permissions.canUseCredential(user, step.get("credentialId").asText())) {
                    validation.addError(stagePath + ".steps[" + s + "].credentialId", "PERMISSION_DENIED",
                            "user cannot use credentialId.");
                }
                if (step.has("kubeConfigId") && step.get("kubeConfigId").isTextual()
                        && !permissions.canUseKubeConfig(user, step.get("kubeConfigId").asText())) {
                    validation.addError(stagePath + ".steps[" + s + "].kubeConfigId", "PERMISSION_DENIED",
                            "user cannot use kubeConfigId.");
                }
            }
            validateStagePermissions(stage.path("parallelStages"), stagePath + ".parallelStages", user, validation);
        }
    }

    private DslRecord migrateIfNeeded(DslRecord record, String user) {
        String version = record.getDsl().path("version").asText();
        if (DslContract.VERSION.equals(version)) {
            return record;
        }
        if (!"0.9".equals(version)) {
            throw new IllegalStateException("Only one previous DSL version can be migrated automatically.");
        }
        JsonNode migratedDsl = DslVersionMigrator.migrate09To10(record.getDsl());
        ValidationResult validation = validator.validate(migratedDsl);
        if (!validation.isValid()) {
            throw new IllegalStateException("Migration produced invalid DSL.");
        }
        String jenkinsfile = renderer.render(modelReader.read(migratedDsl));
        String now = Instant.now().toString();
        return new DslRecord(record.getId(), migratedDsl, record.getDsl(), jenkinsfile,
                DslContract.VERSION, record.getCreatedBy(), user, record.getCreatedAt(), now,
                record.getSyntaxStatus(), true, version);
    }

    private JenkinsSyntaxOutcome validateJenkinsSyntax(String jenkinsfile) {
        if (!externalJenkinsValidation) {
            return new JenkinsSyntaxOutcome("SKIPPED", "Jenkins syntax validation is not configured.");
        }
        try {
            JenkinsSyntaxResult result = jenkins.validateDeclarativePipeline(jenkinsfile);
            if (result.isValid()) {
                return new JenkinsSyntaxOutcome("PASSED", "Jenkins syntax validation passed.");
            }
            return new JenkinsSyntaxOutcome("FAILED", join(result.getMessages(), "; "));
        } catch (JenkinsClientException e) {
            return new JenkinsSyntaxOutcome(statusFor(e), e.getMessage());
        }
    }

    private String saveSyntaxStatus(String status) {
        if ("PASSED".equals(status)) {
            return "PASSED";
        }
        if ("FAILED".equals(status)) {
            return "FAILED";
        }
        return "INCOMPLETE";
    }

    private static String statusFor(JenkinsClientException e) {
        if (e.getCode() == JenkinsClientException.Code.TIMEOUT) {
            return "TIMEOUT";
        }
        if (e.getCode() == JenkinsClientException.Code.AUTH_FAILED) {
            return "AUTH_FAILED";
        }
        if (e.getCode() == JenkinsClientException.Code.INVALID_SYNTAX) {
            return "FAILED";
        }
        return "UNAVAILABLE";
    }

    private static String jenkinsIssueCode(String status) {
        if ("TIMEOUT".equals(status)) {
            return "JENKINS_VALIDATION_TIMEOUT";
        }
        if ("AUTH_FAILED".equals(status)) {
            return "JENKINS_AUTH_FAILED";
        }
        if ("UNAVAILABLE".equals(status)) {
            return "JENKINS_UNAVAILABLE";
        }
        return "JENKINS_VALIDATION_FAILED";
    }

    private static boolean requireRequestText(JsonNode root, String field) {
        return root != null && root.has(field) && root.get(field).isTextual()
                && !root.get(field).asText().trim().isEmpty();
    }

    private static PermissionChecker allowAllPermissions() {
        return new PermissionChecker() {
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
        };
    }

    private static JenkinsClient noopJenkins() {
        return new JenkinsClient() {
            public JenkinsSyntaxResult validateDeclarativePipeline(String jenkinsfile) {
                return JenkinsSyntaxResult.passed();
            }

            public JenkinsExecution submit(String jenkinsfile) {
                return new JenkinsExecution("", "");
            }
        };
    }

    private static String join(List<String> values, String delimiter) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                builder.append(delimiter);
            }
            builder.append(values.get(i));
        }
        return builder.toString();
    }

    public interface DslValidation {
        ValidationResult validate(JsonNode dsl);
    }

    public interface DslModelReader {
        DslModel read(JsonNode dsl);
    }

    public interface JenkinsfileRendering {
        String render(DslModel model);
    }

    private static final class RequestParseResult {
        private final JsonNode dsl;
        private final PipelineDslApiResult result;
        private final String id;
        private final String user;

        private RequestParseResult(JsonNode dsl, PipelineDslApiResult result, String id, String user) {
            this.dsl = dsl;
            this.result = result;
            this.id = id;
            this.user = user;
        }

        private static RequestParseResult success(JsonNode dsl, String id, String user) {
            return new RequestParseResult(dsl, null, id, user);
        }

        private static RequestParseResult error(PipelineDslApiResult result) {
            return new RequestParseResult(null, result, null, null);
        }
    }

    private static final class JenkinsSyntaxOutcome {
        private final String status;
        private final String message;

        private JenkinsSyntaxOutcome(String status, String message) {
            this.status = status;
            this.message = message;
        }
    }
}
