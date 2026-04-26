package com.jerkins.dsl.validation;

public final class ValidationIssue {
    private final String path;
    private final String code;
    private final String message;
    private final String severity;

    public ValidationIssue(String path, String code, String message, String severity) {
        this.path = path;
        this.code = code;
        this.message = message;
        this.severity = severity;
    }

    public String getPath() {
        return path;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public String getSeverity() {
        return severity;
    }

    @Override
    public String toString() {
        return severity + ":" + code + "@" + path;
    }
}
