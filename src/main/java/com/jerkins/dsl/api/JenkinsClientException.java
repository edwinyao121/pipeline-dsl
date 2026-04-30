package com.jerkins.dsl.api;

public final class JenkinsClientException extends RuntimeException {
    public enum Code {
        TIMEOUT,
        AUTH_FAILED,
        UNAVAILABLE,
        INVALID_SYNTAX
    }

    private final Code code;

    public JenkinsClientException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code getCode() {
        return code;
    }
}
