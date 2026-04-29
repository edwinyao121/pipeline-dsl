package com.jerkins.dsl.api;

import com.fasterxml.jackson.databind.JsonNode;

public final class DslRecord {
    private final String id;
    private final JsonNode dsl;
    private final JsonNode originalDsl;
    private final String jenkinsfile;
    private final String dslVersion;
    private final String createdBy;
    private final String updatedBy;
    private final String createdAt;
    private final String updatedAt;
    private final String syntaxStatus;
    private final boolean migrated;
    private final String migratedFromVersion;

    public DslRecord(String id, JsonNode dsl, JsonNode originalDsl, String jenkinsfile, String dslVersion,
            String createdBy, String updatedBy, String createdAt, String updatedAt, String syntaxStatus,
            boolean migrated, String migratedFromVersion) {
        this.id = id;
        this.dsl = dsl;
        this.originalDsl = originalDsl;
        this.jenkinsfile = jenkinsfile;
        this.dslVersion = dslVersion;
        this.createdBy = createdBy;
        this.updatedBy = updatedBy;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.syntaxStatus = syntaxStatus;
        this.migrated = migrated;
        this.migratedFromVersion = migratedFromVersion;
    }

    public String getId() {
        return id;
    }

    public JsonNode getDsl() {
        return dsl;
    }

    public JsonNode getOriginalDsl() {
        return originalDsl;
    }

    public String getJenkinsfile() {
        return jenkinsfile;
    }

    public String getDslVersion() {
        return dslVersion;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }

    public String getSyntaxStatus() {
        return syntaxStatus;
    }

    public boolean isMigrated() {
        return migrated;
    }

    public String getMigratedFromVersion() {
        return migratedFromVersion;
    }
}
