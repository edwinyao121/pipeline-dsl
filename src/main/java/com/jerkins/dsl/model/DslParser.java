package com.jerkins.dsl.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jerkins.dsl.validation.DslValidator;
import com.jerkins.dsl.validation.ValidationResult;

import java.io.IOException;
import java.util.Iterator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class DslParser {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    public DslParseResult parse(String json) {
        JsonNode root;
        try {
            root = MAPPER.readTree(json);
        } catch (IOException e) {
            ValidationResult result = new ValidationResult();
            result.addError("version", "INVALID_TYPE", "DSL input must be valid JSON.");
            return new DslParseResult(null, result);
        }

        ValidationResult validationResult = new DslValidator().validate(root);
        if (!validationResult.isValid()) {
            return new DslParseResult(null, validationResult);
        }
        return new DslParseResult(toModel(root), validationResult);
    }

    private DslModel toModel(JsonNode root) {
        JsonNode pipeline = root.path("pipeline");
        return new DslModel(
                text(root.path("version")),
                new PipelineModel(
                        text(pipeline.path("name")),
                        new AgentModel(text(pipeline.path("agent").path("type")), text(pipeline.path("agent").path("label"))),
                        parameters(pipeline.path("parameters")),
                        environment(pipeline.path("environment")),
                        stages(pipeline.path("stages")),
                        post(pipeline.path("post"))
                )
        );
    }

    private List<ParameterModel> parameters(JsonNode parameters) {
        List<ParameterModel> models = new ArrayList<ParameterModel>();
        for (JsonNode parameter : parameters) {
            models.add(new ParameterModel(
                    text(parameter.path("type")),
                    text(parameter.path("name")),
                    parameter.get("defaultValue"),
                    stringList(parameter.path("choices")),
                    text(parameter.path("description"))
            ));
        }
        return models;
    }

    private List<EnvironmentModel> environment(JsonNode environment) {
        List<EnvironmentModel> models = new ArrayList<EnvironmentModel>();
        for (JsonNode item : environment) {
            models.add(new EnvironmentModel(text(item.path("key")), text(item.path("value")), text(item.path("credentialId"))));
        }
        return models;
    }

    private List<StageModel> stages(JsonNode stages) {
        List<StageModel> models = new ArrayList<StageModel>();
        for (JsonNode stage : stages) {
            models.add(stage(stage));
        }
        return models;
    }

    private StageModel stage(JsonNode stage) {
        List<StepModel> steps = "parallel".equals(text(stage.path("type")))
                ? new ArrayList<StepModel>() : steps(stage.path("steps"));
        return new StageModel(text(stage.path("name")), text(stage.path("type")),
                agent(stage.path("agent")), when(stage.path("when")), steps,
                stages(stage.path("parallelStages")), post(stage.path("post")));
    }

    private AgentModel agent(JsonNode agent) {
        if (agent == null || agent.isMissingNode() || agent.isNull()) {
            return null;
        }
        return new AgentModel(text(agent.path("type")), text(agent.path("label")));
    }

    private WhenModel when(JsonNode when) {
        if (when == null || when.isMissingNode() || when.isNull()) {
            return null;
        }
        return new WhenModel(text(when.path("type")), text(when.path("pattern")),
                text(when.path("name")), text(when.path("value")));
    }

    private List<StepModel> steps(JsonNode steps) {
        List<StepModel> models = new ArrayList<StepModel>();
        for (JsonNode step : steps) {
            models.add(new StepModel(text(step.path("type")), fields(step)));
        }
        return models;
    }

    private PostModel post(JsonNode post) {
        Map<String, List<StepModel>> byCondition = new LinkedHashMap<String, List<StepModel>>();
        if (post == null || post.isMissingNode() || post.isNull()) {
            return new PostModel(byCondition);
        }
        Iterator<String> names = post.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            byCondition.put(name, steps(post.path(name)));
        }
        return new PostModel(byCondition);
    }

    private Map<String, JsonNode> fields(JsonNode object) {
        Map<String, JsonNode> fields = new LinkedHashMap<String, JsonNode>();
        Iterator<String> names = object.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            if (!"type".equals(name)) {
                fields.put(name, object.get(name));
            }
        }
        return fields;
    }

    private List<String> stringList(JsonNode array) {
        List<String> values = new ArrayList<String>();
        for (JsonNode item : array) {
            values.add(item.asText());
        }
        return values;
    }

    private String text(JsonNode node) {
        return node.isMissingNode() || node.isNull() ? null : node.asText();
    }
}
