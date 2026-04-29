package com.jerkins.dsl.model;

public final class WhenModel {
    private final String type;
    private final String pattern;
    private final String name;
    private final String value;

    public WhenModel(String type, String pattern, String name, String value) {
        this.type = type;
        this.pattern = pattern;
        this.name = name;
        this.value = value;
    }

    public String getType() {
        return type;
    }

    public String getPattern() {
        return pattern;
    }

    public String getName() {
        return name;
    }

    public String getValue() {
        return value;
    }
}
