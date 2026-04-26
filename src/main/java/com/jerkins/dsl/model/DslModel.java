package com.jerkins.dsl.model;

public final class DslModel {
    private final String version;
    private final PipelineModel pipeline;

    public DslModel(String version, PipelineModel pipeline) {
        this.version = version;
        this.pipeline = pipeline;
    }

    public String getVersion() {
        return version;
    }

    public PipelineModel getPipeline() {
        return pipeline;
    }
}
