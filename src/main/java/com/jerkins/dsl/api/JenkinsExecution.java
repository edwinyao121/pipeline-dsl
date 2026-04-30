package com.jerkins.dsl.api;

public final class JenkinsExecution {
    private final String queueId;
    private final String buildId;

    public JenkinsExecution(String queueId, String buildId) {
        this.queueId = queueId;
        this.buildId = buildId;
    }

    public String getQueueId() {
        return queueId;
    }

    public String getBuildId() {
        return buildId;
    }
}
