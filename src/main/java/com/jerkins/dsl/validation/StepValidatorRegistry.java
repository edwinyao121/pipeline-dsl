package com.jerkins.dsl.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.jerkins.dsl.contract.DslContract;

import java.util.LinkedHashMap;
import java.util.Map;

public final class StepValidatorRegistry {
    private final Map<String, StepValidator> validators = new LinkedHashMap<String, StepValidator>();

    public StepValidatorRegistry() {
        register("echo", requiredFields("message"));
        register("shell", requiredFields("command"));
        register("bat", requiredFields("command"));
        register("checkoutCode", requiredFields("repoUrl", "branch"));
        register("mavenBuild", requiredFields("goals"));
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

    private static StepValidator requiredFields(final String... fields) {
        return new StepValidator() {
            public void validate(JsonNode step, String path, ValidationResult result) {
                for (String field : fields) {
                    if (!step.has(field) || step.get(field).isNull()) {
                        result.addError(path + "." + field, "REQUIRED", field + " is required.");
                    } else if (!step.get(field).isTextual()) {
                        result.addError(path + "." + field, "INVALID_TYPE", field + " must be a string.");
                    } else if (step.get(field).asText().trim().isEmpty()) {
                        result.addError(path + "." + field, "REQUIRED", field + " is required.");
                    }
                }
                for (String field : DslContract.P0_STEP_REQUIRED_FIELDS.get(step.path("type").asText())) {
                    validateControlledString(step, path, field, result);
                }
                for (String field : DslContract.P0_STEP_OPTIONAL_FIELDS.get(step.path("type").asText())) {
                    validateControlledString(step, path, field, result);
                }
                if (("shell".equals(step.path("type").asText()) || "bat".equals(step.path("type").asText()))
                        && step.has("command") && step.get("command").isTextual()) {
                    validateDangerousCommand(step.get("command").asText(), path + ".command", result);
                }
            }
        };
    }

    private static void validateControlledString(JsonNode step, String path, String field, ValidationResult result) {
        if (step.has(field) && step.get(field).isTextual()
                && !StringRules.hasOnlyControlledVariableReferences(step.get(field).asText())) {
            result.addError(path + "." + field, "INVALID_VARIABLE_REFERENCE",
                    field + " only allows plain strings or controlled variable references.");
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
