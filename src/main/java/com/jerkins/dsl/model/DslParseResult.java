package com.jerkins.dsl.model;

import com.jerkins.dsl.validation.ValidationResult;

public final class DslParseResult {
    private final DslModel model;
    private final ValidationResult validationResult;

    public DslParseResult(DslModel model, ValidationResult validationResult) {
        this.model = model;
        this.validationResult = validationResult;
    }

    public DslModel getModel() {
        return model;
    }

    public ValidationResult getValidationResult() {
        return validationResult;
    }
}
