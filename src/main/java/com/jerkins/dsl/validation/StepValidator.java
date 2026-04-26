package com.jerkins.dsl.validation;

import com.fasterxml.jackson.databind.JsonNode;

interface StepValidator {
    void validate(JsonNode step, String path, ValidationResult result);
}
