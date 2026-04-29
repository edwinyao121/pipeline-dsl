package com.jerkins.dsl.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jerkins.dsl.contract.DslContract;

final class DslVersionMigrator {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private DslVersionMigrator() {
    }

    static JsonNode migrate09To10(JsonNode source) {
        ObjectNode migrated = source.deepCopy();
        migrated.put("version", DslContract.VERSION);
        ObjectNode pipeline = object(migrated, "pipeline");
        JsonNode agent = pipeline.get("agent");
        if (agent != null && agent.isTextual()) {
            ObjectNode agentObject = MAPPER.createObjectNode();
            agentObject.put("type", agent.asText());
            pipeline.set("agent", agentObject);
        }
        for (JsonNode stage : pipeline.path("stages")) {
            if (stage instanceof ObjectNode) {
                ObjectNode stageObject = (ObjectNode) stage;
                if (!stageObject.has("type")) {
                    stageObject.put("type", "normal");
                }
            }
        }
        return migrated;
    }

    private static ObjectNode object(ObjectNode parent, String field) {
        JsonNode value = parent.get(field);
        if (value instanceof ObjectNode) {
            return (ObjectNode) value;
        }
        ObjectNode created = MAPPER.createObjectNode();
        parent.set(field, created);
        return created;
    }
}
