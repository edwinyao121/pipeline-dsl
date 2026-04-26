package com.jerkins.dsl.model;

public final class AgentModel {
    private final String type;
    private final String label;

    public AgentModel(String type, String label) {
        this.type = type;
        this.label = label;
    }

    public String getType() {
        return type;
    }

    public String getLabel() {
        return label;
    }
}
