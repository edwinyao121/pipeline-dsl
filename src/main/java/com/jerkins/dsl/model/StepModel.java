package com.jerkins.dsl.model;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class StepModel {
    private final String type;
    private final Map<String, JsonNode> fields;

    public StepModel(String type, Map<String, JsonNode> fields) {
        this.type = type;
        this.fields = Collections.unmodifiableMap(new LinkedHashMap<String, JsonNode>(fields));
    }

    public String getType() {
        return type;
    }

    public JsonNode getField(String name) {
        return fields.get(name);
    }

    public Map<String, JsonNode> getFields() {
        return fields;
    }
}
