package com.jerkins.dsl.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jerkins.dsl.model.DslModel;
import com.jerkins.dsl.model.DslParseResult;
import com.jerkins.dsl.model.DslParser;
import com.jerkins.dsl.render.JenkinsfileRenderer;
import com.jerkins.dsl.validation.DslValidator;
import com.jerkins.dsl.validation.ValidationIssue;
import com.jerkins.dsl.validation.ValidationResult;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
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

    public PipelineDslApi() {
        this(defaultValidator(), defaultModelReader(), defaultRenderer());
    }

    public PipelineDslApi(DslValidation validator, DslModelReader modelReader, JenkinsfileRendering renderer) {
        this.validator = validator;
        this.modelReader = modelReader;
        this.renderer = renderer;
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
            return ok(validation, jenkinsfile);
        } catch (RuntimeException e) {
            return serverError();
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
        return RequestParseResult.success(dsl);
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

    private List<ValidationIssue> singleIssue(String path, String code, String message) {
        List<ValidationIssue> issues = new ArrayList<ValidationIssue>();
        issues.add(new ValidationIssue(path, code, message, "error"));
        return issues;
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

        private RequestParseResult(JsonNode dsl, PipelineDslApiResult result) {
            this.dsl = dsl;
            this.result = result;
        }

        private static RequestParseResult success(JsonNode dsl) {
            return new RequestParseResult(dsl, null);
        }

        private static RequestParseResult error(PipelineDslApiResult result) {
            return new RequestParseResult(null, result);
        }
    }
}
