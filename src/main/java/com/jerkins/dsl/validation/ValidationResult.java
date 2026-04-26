package com.jerkins.dsl.validation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ValidationResult {
    private final List<ValidationIssue> errors = new ArrayList<ValidationIssue>();
    private final List<ValidationIssue> warnings = new ArrayList<ValidationIssue>();

    public boolean isValid() {
        return errors.isEmpty();
    }

    public List<ValidationIssue> getErrors() {
        return Collections.unmodifiableList(errors);
    }

    public List<ValidationIssue> getWarnings() {
        return Collections.unmodifiableList(warnings);
    }

    public List<ValidationIssue> getIssues() {
        List<ValidationIssue> issues = new ArrayList<ValidationIssue>();
        issues.addAll(errors);
        issues.addAll(warnings);
        return Collections.unmodifiableList(issues);
    }

    public void addError(String path, String code, String message) {
        errors.add(new ValidationIssue(path, code, message, "error"));
    }

    public void addWarning(String path, String code, String message) {
        warnings.add(new ValidationIssue(path, code, message, "warning"));
    }
}
