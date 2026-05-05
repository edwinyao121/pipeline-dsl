package com.jerkins.dsl.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jerkins.dsl.contract.DslContract;

import java.util.Arrays;
import java.io.IOException;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

public final class DslValidator {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final StepValidatorRegistry stepValidators;

    public DslValidator() {
        this(new StepValidatorRegistry());
    }

    public DslValidator(StepValidatorRegistry stepValidators) {
        this.stepValidators = stepValidators;
    }

    public ValidationResult validate(String json) {
        try {
            return validate(MAPPER.readTree(json));
        } catch (IOException e) {
            ValidationResult result = new ValidationResult();
            result.addError("version", "INVALID_TYPE", "DSL input must be valid JSON.");
            return result;
        }
    }

    public ValidationResult validate(JsonNode root) {
        ValidationResult result = new ValidationResult();
        if (root == null || !root.isObject()) {
            result.addError("version", "INVALID_TYPE", "DSL input must be a JSON object.");
            return result;
        }

        validateVersion(root, result);
        JsonNode pipeline = root.get("pipeline");
        if (pipeline == null || pipeline.isNull()) {
            result.addError("pipeline", "REQUIRED", "pipeline is required.");
            return result;
        }
        if (!pipeline.isObject()) {
            result.addError("pipeline", "INVALID_TYPE", "pipeline must be an object.");
            return result;
        }

        validatePipeline(pipeline, result);
        return result;
    }

    private void validateVersion(JsonNode root, ValidationResult result) {
        if (!root.has("version") || root.get("version").isNull()) {
            result.addError("version", "REQUIRED", "version is required.");
            return;
        }
        if (!root.get("version").isTextual()) {
            result.addError("version", "INVALID_TYPE", "version must be a string.");
            return;
        }
        if (root.get("version").asText().trim().isEmpty()) {
            result.addError("version", "REQUIRED", "version is required.");
            return;
        }
        if (!DslContract.VERSION.equals(root.get("version").asText())) {
            result.addError("version", "UNSUPPORTED_VERSION", "version must be 1.0.");
        }
    }

    private void validatePipeline(JsonNode pipeline, ValidationResult result) {
        rejectUnknownFields(pipeline, "pipeline", setOf("name", "agent", "parameters", "environment", "stages", "post"), result);
        requireText(pipeline, "name", "pipeline.name", result);
        validateAgent(pipeline.get("agent"), "pipeline.agent", result);
        validateParameters(pipeline.get("parameters"), result);
        Set<String> environmentKeys = validateEnvironment(pipeline.get("environment"), result);
        validateStages(pipeline.get("stages"), pipeline.path("agent").path("type").asText(), environmentKeys, result);
        validatePost(pipeline.get("post"), "pipeline.post", result);
    }

    private void validateAgent(JsonNode agent, String path, ValidationResult result) {
        if (agent == null || agent.isNull()) {
            result.addError(path, "REQUIRED", "agent is required.");
            return;
        }
        if (!agent.isObject()) {
            result.addError(path, "INVALID_TYPE", "agent must be an object.");
            return;
        }
        rejectUnknownFields(agent, path, setOf("type", "label"), result);
        if (requireText(agent, "type", path + ".type", result)) {
            String type = agent.get("type").asText();
            if (!DslContract.P0_AGENT_TYPES.contains(type)) {
                result.addError(path + ".type", "INVALID_ENUM", "agent type must be any, label, or none.");
            } else if ("label".equals(type)) {
                requireText(agent, "label", path + ".label", result);
            }
        }
    }

    private void validateParameters(JsonNode parameters, ValidationResult result) {
        if (parameters == null || parameters.isNull()) {
            return;
        }
        if (!parameters.isArray()) {
            result.addError("pipeline.parameters", "INVALID_TYPE", "parameters must be an array.");
            return;
        }
        Set<String> names = new HashSet<String>();
        for (int i = 0; i < parameters.size(); i++) {
            JsonNode parameter = parameters.get(i);
            String path = "pipeline.parameters[" + i + "]";
            if (!parameter.isObject()) {
                result.addError(path, "INVALID_TYPE", "parameter must be an object.");
                continue;
            }
            if (requireText(parameter, "type", path + ".type", result)) {
                String type = parameter.get("type").asText();
                if (!DslContract.P0_PARAMETER_TYPES.contains(type)) {
                    result.addError(path + ".type", "INVALID_ENUM", "parameter type is outside P0 scope.");
                } else {
                    rejectUnknownFields(parameter, path, parameterFields(type), result);
                }
                if ("choice".equals(type)) {
                    validateChoices(parameter.get("choices"), path + ".choices", result);
                }
            }
            if (requireText(parameter, "name", path + ".name", result)) {
                trackDuplicate(names, parameter.get("name").asText(), path + ".name", result);
            }
        }
    }

    private void validateChoices(JsonNode choices, String path, ValidationResult result) {
        if (choices == null || choices.isNull()) {
            result.addError(path, "REQUIRED", "choices is required.");
            return;
        }
        if (!choices.isArray()) {
            result.addError(path, "INVALID_TYPE", "choices must be an array.");
            return;
        }
        if (choices.size() == 0) {
            result.addError(path, "EMPTY_ARRAY", "choices must contain at least one item.");
        }
    }

    private Set<String> validateEnvironment(JsonNode environment, ValidationResult result) {
        Set<String> keys = new HashSet<String>();
        if (environment == null || environment.isNull()) {
            return keys;
        }
        if (!environment.isArray()) {
            result.addError("pipeline.environment", "INVALID_TYPE", "environment must be an array.");
            return keys;
        }
        for (int i = 0; i < environment.size(); i++) {
            JsonNode item = environment.get(i);
            String path = "pipeline.environment[" + i + "]";
            if (!item.isObject()) {
                result.addError(path, "INVALID_TYPE", "environment item must be an object.");
                continue;
            }
            rejectUnknownFields(item, path, setOf("key", "value", "credentialId"), result);
            if (requireText(item, "key", path + ".key", result)) {
                String key = item.get("key").asText();
                trackDuplicate(keys, key, path + ".key", result);
                if (DslContract.JENKINS_RESERVED_ENVIRONMENT_KEYS.contains(key)) {
                    result.addError(path + ".key", "RESERVED_ENVIRONMENT_KEY", "environment key is reserved by Jenkins.");
                }
            }
            boolean hasValue = item.has("value") && !item.get("value").isNull();
            boolean hasCredential = item.has("credentialId") && !item.get("credentialId").isNull();
            if (hasValue && hasCredential) {
                result.addError(path, "MUTUALLY_EXCLUSIVE_FIELDS", "environment item must use value or credentialId, not both.");
            } else if (!hasValue && !hasCredential) {
                result.addError(path + ".value", "REQUIRED", "value or credentialId is required.");
            }
            if (hasValue && requireText(item, "value", path + ".value", result)) {
                String value = item.get("value").asText();
                if (StringRules.hasGroovyInjectionRisk(value)) {
                    result.addError(path + ".value", "GROOVY_INJECTION_RISK", "environment value appears to contain Groovy/script structure.");
                } else if (!StringRules.hasOnlyControlledVariableReferences(value)) {
                    result.addError(path + ".value", "INVALID_VARIABLE_REFERENCE", "environment value only allows controlled variable references.");
                }
            }
            if (hasCredential) {
                requireText(item, "credentialId", path + ".credentialId", result);
            }
        }
        return keys;
    }

    private void validateStages(JsonNode stages, String pipelineAgentType, Set<String> environmentKeys, ValidationResult result) {
        if (stages == null || stages.isNull()) {
            result.addError("pipeline.stages", "REQUIRED", "stages is required.");
            return;
        }
        if (!stages.isArray()) {
            result.addError("pipeline.stages", "INVALID_TYPE", "stages must be an array.");
            return;
        }
        if (stages.size() == 0) {
            result.addError("pipeline.stages", "EMPTY_ARRAY", "stages must contain at least one stage.");
            return;
        }
        Set<String> names = new HashSet<String>();
        Set<String> outputVariables = new HashSet<String>();
        for (int i = 0; i < stages.size(); i++) {
            JsonNode stage = stages.get(i);
            String path = "pipeline.stages[" + i + "]";
            if (!stage.isObject()) {
                result.addError(path, "INVALID_TYPE", "stage must be an object.");
                continue;
            }
            validateStage(stage, path, names, pipelineAgentType, false, environmentKeys, outputVariables,
                    hasEarlierManualApproval(stages, i), hasEarlierDockerBuild(stages, i), result);
        }
    }

    private void validateStage(JsonNode stage, String path, Set<String> siblingNames, String pipelineAgentType,
            boolean insideParallel, Set<String> environmentKeys, Set<String> outputVariables,
            boolean earlierManualApproval, boolean earlierDockerBuild, ValidationResult result) {
        rejectUnknownFields(stage, path, setOf("id", "name", "type", "steps", "post", "agent", "when", "parallelStages"), result);
        if (requireText(stage, "name", path + ".name", result)) {
            String name = stage.get("name").asText();
            trackDuplicate(siblingNames, name, path + ".name", result);
            if (name.toLowerCase().contains("prod") || name.toLowerCase().contains("production")) {
                result.addWarning(path + ".name", "BEST_PRACTICE_WARNING", "production-like wording should be reviewed before execution.");
            }
        }
        if (!requireText(stage, "type", path + ".type", result)) {
            return;
        }
        String type = stage.get("type").asText();
        if (!"normal".equals(type) && !"parallel".equals(type)) {
            result.addError(path + ".type", "INVALID_ENUM", "stage type must be normal or parallel.");
            return;
        }
        if (insideParallel && "parallel".equals(type)) {
            result.addError(path + ".type", "NESTED_PARALLEL_UNSUPPORTED", "parallel stages support one level only.");
            return;
        }
        if (stage.has("agent")) {
            validateAgent(stage.get("agent"), path + ".agent", result);
        }
        validateWhen(stage.get("when"), path + ".when", result);
        if ("parallel".equals(type)) {
            validateParallelStage(stage, path, pipelineAgentType, earlierManualApproval, earlierDockerBuild,
                    environmentKeys, outputVariables, result);
            validatePost(stage.get("post"), path + ".post", result);
            return;
        }
        if (stage.has("parallelStages")) {
            result.addError(path + ".parallelStages", "INVALID_TYPE", "normal stage must not define parallelStages.");
        }
        if ("none".equals(pipelineAgentType) && !stage.has("agent")) {
            result.addError(path + ".agent", "AGENT_REQUIRED",
                    "stage-level agent is required when pipeline agent is none.");
        }
        validateSteps(stage.get("steps"), path + ".steps", result);
        validateOutputVariables(stage.path("steps"), path + ".steps", environmentKeys, outputVariables, result);
        validateStageBusinessRules(stage, path, earlierManualApproval, earlierDockerBuild, result);
        validatePost(stage.get("post"), path + ".post", result);
    }

    private void validateParallelStage(JsonNode stage, String path, String pipelineAgentType,
            boolean earlierManualApproval, boolean earlierDockerBuild, Set<String> environmentKeys,
            Set<String> outputVariables, ValidationResult result) {
        if (stage.has("steps")) {
            result.addError(path + ".steps", "INVALID_TYPE", "parallel stage must use parallelStages instead of steps.");
        }
        JsonNode parallelStages = stage.get("parallelStages");
        if (parallelStages == null || parallelStages.isNull()) {
            result.addError(path + ".parallelStages", "REQUIRED", "parallelStages is required.");
            return;
        }
        if (!parallelStages.isArray()) {
            result.addError(path + ".parallelStages", "INVALID_TYPE", "parallelStages must be an array.");
            return;
        }
        if (parallelStages.size() == 0) {
            result.addError(path + ".parallelStages", "EMPTY_ARRAY", "parallelStages must contain at least one stage.");
            return;
        }
        Set<String> names = new HashSet<String>();
        for (int i = 0; i < parallelStages.size(); i++) {
            JsonNode child = parallelStages.get(i);
            String childPath = path + ".parallelStages[" + i + "]";
            if (!child.isObject()) {
                result.addError(childPath, "INVALID_TYPE", "parallel child stage must be an object.");
                continue;
            }
            validateStage(child, childPath, names, pipelineAgentType, true, environmentKeys, outputVariables,
                    earlierManualApproval, earlierDockerBuild, result);
        }
    }

    private void validateWhen(JsonNode when, String path, ValidationResult result) {
        if (when == null || when.isNull()) {
            return;
        }
        if (!when.isObject()) {
            result.addError(path, "INVALID_TYPE", "when must be an object.");
            return;
        }
        if (!requireText(when, "type", path + ".type", result)) {
            return;
        }
        String type = when.get("type").asText();
        if ("branch".equals(type)) {
            rejectUnknownFields(when, path, setOf("type", "pattern"), result);
            if (requireText(when, "pattern", path + ".pattern", result)) {
                validateControlledText(when.get("pattern").asText(), path + ".pattern", result);
                warnForBranchKeyword(when.get("pattern").asText(), path + ".pattern", result);
            }
        } else if ("environment".equals(type)) {
            rejectUnknownFields(when, path, setOf("type", "name", "value"), result);
            if (requireText(when, "name", path + ".name", result)) {
                validateControlledText(when.get("name").asText(), path + ".name", result);
            }
            if (requireText(when, "value", path + ".value", result)) {
                validateControlledText(when.get("value").asText(), path + ".value", result);
            }
        } else {
            result.addError(path + ".type", "INVALID_ENUM", "when type must be branch or environment.");
        }
    }

    private void validateStageBusinessRules(JsonNode stage, String path, boolean earlierManualApproval,
            boolean earlierDockerBuild, ValidationResult result) {
        boolean sameStageManualApproval = hasStepType(stage.path("steps"), "manualApproval");
        boolean dockerBuildSeen = earlierDockerBuild;
        JsonNode steps = stage.path("steps");
        for (int i = 0; i < steps.size(); i++) {
            JsonNode step = steps.get(i);
            String stepPath = path + ".steps[" + i + "]";
            String type = step.path("type").asText();
            if ("checkoutCode".equals(type) && step.has("branch") && step.get("branch").isTextual()) {
                warnForBranchKeyword(step.get("branch").asText(), stepPath + ".branch", result);
            }
            if ("dockerPush".equals(type) && !dockerBuildSeen) {
                result.addWarning(stepPath, "BEST_PRACTICE_WARNING", "dockerPush appears before any dockerBuild step.");
            }
            if ("k8sDeploy".equals(type)) {
                if (step.has("namespace") && step.get("namespace").isTextual()
                        && isProductionLike(step.get("namespace").asText())) {
                    result.addWarning(stepPath + ".namespace", "BEST_PRACTICE_WARNING",
                            "production-like namespace should be reviewed before execution.");
                }
                if (step.has("deployTarget") && step.get("deployTarget").isTextual()
                        && "prod".equals(step.get("deployTarget").asText())
                        && !earlierManualApproval && !sameStageManualApproval) {
                    result.addError(stepPath, "PROD_DEPLOY_REQUIRES_APPROVAL",
                            "k8sDeploy with deployTarget=prod requires manualApproval before or in the same stage.");
                }
            }
            if ("dockerBuild".equals(type)) {
                dockerBuildSeen = true;
            }
        }
    }

    private boolean hasEarlierManualApproval(JsonNode stages, int currentIndex) {
        for (int i = 0; i < currentIndex; i++) {
            if (hasStepType(stages.path(i).path("steps"), "manualApproval")) {
                return true;
            }
        }
        return false;
    }

    private boolean hasEarlierDockerBuild(JsonNode stages, int currentIndex) {
        for (int i = 0; i < currentIndex; i++) {
            if (hasStepType(stages.path(i).path("steps"), "dockerBuild")) {
                return true;
            }
        }
        return false;
    }

    private boolean hasStepType(JsonNode steps, String type) {
        for (JsonNode step : steps) {
            if (type.equals(step.path("type").asText())) {
                return true;
            }
        }
        return false;
    }

    private void validatePost(JsonNode post, String path, ValidationResult result) {
        if (post == null || post.isNull()) {
            return;
        }
        if (!post.isObject()) {
            result.addError(path, "INVALID_TYPE", "post must be an object.");
            return;
        }
        Iterator<String> fields = post.fieldNames();
        while (fields.hasNext()) {
            String field = fields.next();
            String fieldPath = path + "." + field;
            if (!DslContract.P0_POST_CONDITIONS.contains(field)) {
                result.addError(fieldPath, "INVALID_ENUM", "post condition is outside P0 scope.");
                continue;
            }
            validateSteps(post.get(field), fieldPath, result);
        }
    }

    private void validateSteps(JsonNode steps, String path, ValidationResult result) {
        if (steps == null || steps.isNull()) {
            result.addError(path, "REQUIRED", "steps is required.");
            return;
        }
        if (!steps.isArray()) {
            result.addError(path, "INVALID_TYPE", "steps must be an array.");
            return;
        }
        if (steps.size() == 0) {
            result.addError(path, "EMPTY_ARRAY", "steps must contain at least one step.");
            return;
        }
        for (int i = 0; i < steps.size(); i++) {
            JsonNode step = steps.get(i);
            String stepPath = path + "[" + i + "]";
            if (!step.isObject()) {
                result.addError(stepPath, "INVALID_TYPE", "step must be an object.");
                continue;
            }
            if (!requireText(step, "type", stepPath + ".type", result)) {
                continue;
            }
            rejectUnknownStepFields(step, stepPath, result);
            stepValidators.validate(step, stepPath, result);
        }
    }

    private void validateOutputVariables(JsonNode steps, String path, Set<String> environmentKeys,
            Set<String> outputVariables, ValidationResult result) {
        for (int i = 0; i < steps.size(); i++) {
            JsonNode step = steps.get(i);
            if (!"shell".equals(step.path("type").asText()) || !step.has("outputVariable")
                    || !step.get("outputVariable").isTextual()) {
                continue;
            }
            String name = step.get("outputVariable").asText();
            String outputPath = path + "[" + i + "].outputVariable";
            if (!StringRules.isValidEnvVariableName(name)
                    || DslContract.JENKINS_RESERVED_ENVIRONMENT_KEYS.contains(name)) {
                continue;
            }
            if (environmentKeys.contains(name)) {
                result.addError(outputPath, "DUPLICATE_NAME",
                        "outputVariable must not duplicate pipeline.environment key.");
            } else {
                trackDuplicate(outputVariables, name, outputPath, result);
            }
        }
    }

    private void rejectUnknownStepFields(JsonNode step, String path, ValidationResult result) {
        String type = step.path("type").asText();
        if (!DslContract.P0_STEP_TYPES.contains(type)) {
            return;
        }
        Set<String> fields = new HashSet<String>();
        fields.add("type");
        fields.addAll(DslContract.P0_STEP_REQUIRED_FIELDS.get(type));
        fields.addAll(DslContract.P0_STEP_OPTIONAL_FIELDS.get(type));
        rejectUnknownFields(step, path, fields, result);
    }

    private void validateControlledText(String value, String path, ValidationResult result) {
        if (StringRules.hasGroovyInjectionRisk(value)) {
            result.addError(path, "GROOVY_INJECTION_RISK", "value appears to contain Groovy/script structure.");
        } else if (!StringRules.hasOnlyControlledVariableReferences(value)) {
            result.addError(path, "INVALID_VARIABLE_REFERENCE", "value only allows controlled variable references.");
        }
    }

    private void warnForBranchKeyword(String value, String path, ValidationResult result) {
        String normalized = value.toLowerCase();
        if ("main".equals(normalized) || "master".equals(normalized) || normalized.startsWith("release")) {
            result.addWarning(path, "BEST_PRACTICE_WARNING", "main/master/release branch should be reviewed before execution.");
        }
    }

    private boolean isProductionLike(String value) {
        String normalized = value.toLowerCase();
        return normalized.contains("prod") || normalized.contains("production");
    }

    private boolean requireText(JsonNode object, String field, String path, ValidationResult result) {
        if (!object.has(field) || object.get(field).isNull()) {
            result.addError(path, "REQUIRED", field + " is required.");
            return false;
        }
        if (!object.get(field).isTextual()) {
            result.addError(path, "INVALID_TYPE", field + " must be a string.");
            return false;
        }
        if (object.get(field).asText().trim().isEmpty()) {
            result.addError(path, "REQUIRED", field + " is required.");
            return false;
        }
        return true;
    }

    private void trackDuplicate(Set<String> values, String value, String path, ValidationResult result) {
        if (!values.add(value)) {
            result.addError(path, "DUPLICATE_NAME", "name must be unique within its sibling collection.");
        }
    }

    private void rejectUnknownFields(JsonNode object, String path, Set<String> allowedFields, ValidationResult result) {
        Iterator<String> names = object.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            if (!allowedFields.contains(name)) {
                result.addError(path + "." + name, "UNKNOWN_FIELD", name + " is not defined by the DSL contract.");
            }
        }
    }

    private Set<String> parameterFields(String type) {
        if ("string".equals(type)) {
            return setOf("type", "name", "defaultValue", "description");
        }
        if ("choice".equals(type)) {
            return setOf("type", "name", "choices", "description");
        }
        return setOf("type", "name", "defaultValue", "description");
    }

    private Set<String> setOf(String... values) {
        return new HashSet<String>(Arrays.asList(values));
    }
}
