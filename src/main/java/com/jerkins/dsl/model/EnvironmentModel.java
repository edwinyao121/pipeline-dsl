package com.jerkins.dsl.model;

public final class EnvironmentModel {
    private final String key;
    private final String value;
    private final String credentialId;

    public EnvironmentModel(String key, String value, String credentialId) {
        this.key = key;
        this.value = value;
        this.credentialId = credentialId;
    }

    public String getKey() {
        return key;
    }

    public String getValue() {
        return value;
    }

    public String getCredentialId() {
        return credentialId;
    }
}
