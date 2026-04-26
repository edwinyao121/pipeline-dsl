package com.jerkins.dsl.model;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ParameterModel {
    private final String type;
    private final String name;
    private final JsonNode defaultValue;
    private final List<String> choices;
    private final String description;

    public ParameterModel(String type, String name, JsonNode defaultValue, List<String> choices, String description) {
        this.type = type;
        this.name = name;
        this.defaultValue = defaultValue;
        this.choices = Collections.unmodifiableList(new ArrayList<String>(choices));
        this.description = description;
    }

    public String getType() {
        return type;
    }

    public String getName() {
        return name;
    }

    public JsonNode getDefaultValue() {
        return defaultValue;
    }

    public List<String> getChoices() {
        return choices;
    }

    public String getDescription() {
        return description;
    }
}
