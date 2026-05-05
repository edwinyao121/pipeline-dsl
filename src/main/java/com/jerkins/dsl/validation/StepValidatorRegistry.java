package com.jerkins.dsl.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.jerkins.dsl.contract.DslContract;

import java.util.LinkedHashMap;
import java.util.Map;

public final class StepValidatorRegistry {
    private final Map<String, StepValidator> validators = new LinkedHashMap<String, StepValidator>();

    public StepValidatorRegistry() {
        register("echo", stringFields());
        register("shell", new StepValidator() {
            public void validate(JsonNode step, String path, ValidationResult result) {
                validateStringFields(step, path, result);
                validateOutputVariable(step, path, result);
            }
        });
        register("bat", stringFields());
        register("checkoutCode", stringFields());
        register("mavenBuild", new StepValidator() {
            public void validate(JsonNode step, String path, ValidationResult result) {
                validateStringFields(step, path, result);
                validateOptionalBoolean(step, path, "skipTests", result);
            }
        });
        register("npmBuild", new StepValidator() {
            public void validate(JsonNode step, String path, ValidationResult result) {
                validateStringFields(step, path, result);
                validateOptionalBoolean(step, path, "install", result);
            }
        });
        register("dockerBuild", stringFields());
        register("dockerPush", stringFields());
        register("archiveArtifacts", new StepValidator() {
            public void validate(JsonNode step, String path, ValidationResult result) {
                validateStringFields(step, path, result);
                validateOptionalBoolean(step, path, "fingerprint", result);
                validateOptionalBoolean(step, path, "allowEmptyArchive", result);
            }
        });
        register("junitReport", new StepValidator() {
            public void validate(JsonNode step, String path, ValidationResult result) {
                validateStringFields(step, path, result);
                validateOptionalBoolean(step, path, "allowEmptyResults", result);
            }
        });
        register("manualApproval", new StepValidator() {
            public void validate(JsonNode step, String path, ValidationResult result) {
                validateStringFields(step, path, result);
                validateOptionalPositiveInteger(step, path, "timeoutMinutes", result);
            }
        });
        register("k8sDeploy", new StepValidator() {
            public void validate(JsonNode step, String path, ValidationResult result) {
                validateStringFields(step, path, result);
                if (step.has("deployTarget") && step.get("deployTarget").isTextual()
                        && !DslContract.DEPLOY_TARGETS.contains(step.get("deployTarget").asText())) {
                    result.addError(path + ".deployTarget", "INVALID_ENUM", "deployTarget must be dev, test, staging, or prod.");
                }
            }
        });
    }

    public void register(String type, StepValidator validator) {
        validators.put(type, validator);
    }

    public boolean supports(String type) {
        return validators.containsKey(type);
    }

    public void validate(JsonNode step, String path, ValidationResult result) {
        String type = step.path("type").asText();
        StepValidator validator = validators.get(type);
        if (validator == null) {
            result.addError(path + ".type", "UNKNOWN_STEP", type + " is outside the P0 step whitelist.");
            return;
        }
        validator.validate(step, path, result);
    }

    private static StepValidator stringFields() {
        return new StepValidator() {
            public void validate(JsonNode step, String path, ValidationResult result) {
                validateStringFields(step, path, result);
            }
        };
    }

    private static void validateStringFields(JsonNode step, String path, ValidationResult result) {
        String type = step.path("type").asText();
        for (String field : DslContract.P0_STEP_REQUIRED_FIELDS.get(type)) {
            validateRequiredText(step, path, field, result);
        }
        for (String field : DslContract.P0_STEP_REQUIRED_FIELDS.get(type)) {
            validateControlledString(step, path, field, result);
        }
        for (String field : DslContract.P0_STEP_OPTIONAL_FIELDS.get(type)) {
            validateControlledString(step, path, field, result);
        }
        if (("shell".equals(type) || "bat".equals(type)) && step.has("command") && step.get("command").isTextual()) {
            validateDangerousCommand(step.get("command").asText(), path + ".command", result);
        }
    }

    private static void validateRequiredText(JsonNode step, String path, String field, ValidationResult result) {
        if (!step.has(field) || step.get(field).isNull()) {
            result.addError(path + "." + field, "REQUIRED", field + " is required.");
        } else if (!step.get(field).isTextual()) {
            result.addError(path + "." + field, "INVALID_TYPE", field + " must be a string.");
        } else if (step.get(field).asText().trim().isEmpty()) {
            result.addError(path + "." + field, "REQUIRED", field + " is required.");
        }
    }

    private static void validateControlledString(JsonNode step, String path, String field, ValidationResult result) {
        if (step.has(field) && step.get(field).isTextual()
                && !StringRules.hasOnlyControlledVariableReferences(step.get(field).asText())) {
            result.addError(path + "." + field, "INVALID_VARIABLE_REFERENCE",
                    field + " only allows plain strings or controlled variable references.");
        }
    }

    private static void validateOptionalBoolean(JsonNode step, String path, String field, ValidationResult result) {
        if (step.has(field) && !step.get(field).isBoolean()) {
            result.addError(path + "." + field, "INVALID_TYPE", field + " must be a boolean.");
        }
    }

    private static void validateOptionalPositiveInteger(JsonNode step, String path, String field, ValidationResult result) {
        if (!step.has(field)) {
            return;
        }
        if (!step.get(field).isInt()) {
            result.addError(path + "." + field, "INVALID_TYPE", field + " must be an integer.");
        } else if (step.get(field).asInt() < 1) {
            result.addError(path + "." + field, "INVALID_NUMBER", field + " must be greater than zero.");
        }
    }

    private static void validateOutputVariable(JsonNode step, String path, ValidationResult result) {
        if (!step.has("outputVariable") || step.get("outputVariable").isNull()) {
            return;
        }
        JsonNode outputVariable = step.get("outputVariable");
        if (!outputVariable.isTextual()) {
            result.addError(path + ".outputVariable", "INVALID_TYPE", "outputVariable must be a string.");
            return;
        }
        String name = outputVariable.asText();
        if (!StringRules.isValidEnvVariableName(name)) {
            result.addError(path + ".outputVariable", "INVALID_VARIABLE_NAME",
                    "outputVariable must match ^[A-Z][A-Z0-9_]{0,63}$.");
        } else if (DslContract.JENKINS_RESERVED_ENVIRONMENT_KEYS.contains(name)) {
            result.addError(path + ".outputVariable", "RESERVED_ENVIRONMENT_KEY",
                    "outputVariable cannot override Jenkins reserved variable.");
        }
    }

    private static void validateDangerousCommand(String command, String path, ValidationResult result) {
        String normalized = command.toLowerCase();
        for (String fragment : DslContract.DANGEROUS_COMMAND_FRAGMENTS) {
            if (normalized.contains(fragment.toLowerCase())) {
                result.addError(path, "DANGEROUS_COMMAND", "command contains a blocked high-risk fragment.");
                return;
            }
        }
    }
}
