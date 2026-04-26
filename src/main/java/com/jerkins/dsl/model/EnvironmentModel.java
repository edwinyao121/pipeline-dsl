package com.jerkins.dsl.model;

public final class EnvironmentModel {
    private final String key;
    private final String value;

    public EnvironmentModel(String key, String value) {
        this.key = key;
        this.value = value;
    }

    public String getKey() {
        return key;
    }

    public String getValue() {
        return value;
    }
}
