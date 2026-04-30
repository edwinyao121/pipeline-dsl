package com.jerkins.dsl.api;

public final class PipelineDslApiResult {
    private final int statusCode;
    private final String body;

    public PipelineDslApiResult(int statusCode, String body) {
        this.statusCode = statusCode;
        this.body = body;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public String getBody() {
        return body;
    }
}
