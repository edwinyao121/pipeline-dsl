package com.jerkins.dsl.render;

import com.fasterxml.jackson.databind.JsonNode;
import com.jerkins.dsl.model.AgentModel;
import com.jerkins.dsl.model.EnvironmentModel;
import com.jerkins.dsl.model.DslModel;
import com.jerkins.dsl.model.ParameterModel;
import com.jerkins.dsl.model.PipelineModel;
import com.jerkins.dsl.model.PostModel;
import com.jerkins.dsl.model.StageModel;
import com.jerkins.dsl.model.StepModel;
import com.jerkins.dsl.model.WhenModel;

import java.util.List;

public final class JenkinsfileRenderer {
    private static final String[] POST_ORDER = {"success", "failure", "always"};

    private final StepRendererRegistry stepRenderers;

    public JenkinsfileRenderer() {
        this(new StepRendererRegistry());
    }

    public JenkinsfileRenderer(StepRendererRegistry stepRenderers) {
        this.stepRenderers = stepRenderers;
    }

    public String render(DslModel model) {
        RenderContext context = new RenderContext();
        PipelineModel pipeline = model.getPipeline();

        context.line("pipeline {");
        context.indent();
        renderAgent(pipeline, context);
        context.blankLine();
        if (!pipeline.getParameters().isEmpty()) {
            renderParameters(pipeline, context);
            context.blankLine();
        }
        if (!pipeline.getEnvironment().isEmpty()) {
            renderEnvironment(pipeline, context);
            context.blankLine();
        }
        renderStages(pipeline, context);
        if (hasPostSteps(pipeline.getPost())) {
            context.blankLine();
            renderPost(pipeline.getPost(), context);
        }
        context.outdent();
        context.line("}");
        return context.finish();
    }

    private void renderAgent(PipelineModel pipeline, RenderContext context) {
        if ("any".equals(pipeline.getAgent().getType())) {
            context.line("agent any");
            return;
        }
        if ("none".equals(pipeline.getAgent().getType())) {
            context.line("agent none");
            return;
        }
        context.line("agent {");
        context.indent();
        context.line("label " + GroovyStrings.quote(pipeline.getAgent().getLabel()));
        context.outdent();
        context.line("}");
    }

    private void renderParameters(PipelineModel pipeline, RenderContext context) {
        context.line("parameters {");
        context.indent();
        for (ParameterModel parameter : pipeline.getParameters()) {
            if ("string".equals(parameter.getType())) {
                renderStringParameter(parameter, context);
            } else if ("choice".equals(parameter.getType())) {
                renderChoiceParameter(parameter, context);
            } else if ("boolean".equals(parameter.getType())) {
                renderBooleanParameter(parameter, context);
            }
        }
        context.outdent();
        context.line("}");
    }

    private void renderStringParameter(ParameterModel parameter, RenderContext context) {
        context.line("string(name: " + GroovyStrings.quote(parameter.getName())
                + ", defaultValue: " + GroovyStrings.quote(textOrDefault(parameter.getDefaultValue(), ""))
                + ", description: " + GroovyStrings.quote(description(parameter)) + ")");
    }

    private void renderChoiceParameter(ParameterModel parameter, RenderContext context) {
        StringBuilder choices = new StringBuilder("[");
        for (int i = 0; i < parameter.getChoices().size(); i++) {
            if (i > 0) {
                choices.append(", ");
            }
            choices.append(GroovyStrings.quote(parameter.getChoices().get(i)));
        }
        choices.append("]");
        context.line("choice(name: " + GroovyStrings.quote(parameter.getName())
                + ", choices: " + choices
                + ", description: " + GroovyStrings.quote(description(parameter)) + ")");
    }

    private void renderBooleanParameter(ParameterModel parameter, RenderContext context) {
        context.line("booleanParam(name: " + GroovyStrings.quote(parameter.getName())
                + ", defaultValue: " + booleanOrDefault(parameter.getDefaultValue(), false)
                + ", description: " + GroovyStrings.quote(description(parameter)) + ")");
    }

    private void renderEnvironment(PipelineModel pipeline, RenderContext context) {
        context.line("environment {");
        context.indent();
        for (EnvironmentModel item : pipeline.getEnvironment()) {
            if (item.getCredentialId() != null) {
                context.line(item.getKey() + " = credentials(" + GroovyStrings.quote(item.getCredentialId()) + ")");
            } else {
                context.line(item.getKey() + " = " + GroovyStrings.quote(item.getValue()));
            }
        }
        context.outdent();
        context.line("}");
    }

    private void renderStages(PipelineModel pipeline, RenderContext context) {
        context.line("stages {");
        context.indent();
        List<StageModel> stages = pipeline.getStages();
        for (int i = 0; i < stages.size(); i++) {
            if (i > 0) {
                context.blankLine();
            }
            renderStage(stages.get(i), context);
        }
        context.outdent();
        context.line("}");
    }

    private void renderStage(StageModel stage, RenderContext context) {
        context.line("stage(" + GroovyStrings.quote(stage.getName()) + ") {");
        context.indent();
        renderStageAgent(stage.getAgent(), context);
        renderWhen(stage.getWhen(), context);
        if ("parallel".equals(stage.getType())) {
            context.line("parallel {");
            context.indent();
            for (StageModel parallelStage : stage.getParallelStages()) {
                renderStage(parallelStage, context);
            }
            context.outdent();
            context.line("}");
            context.outdent();
            context.line("}");
            return;
        }
        context.line("steps {");
        context.indent();
        renderSteps(stage.getSteps(), context);
        context.outdent();
        context.line("}");
        if (hasPostSteps(stage.getPost())) {
            renderPost(stage.getPost(), context);
        }
        context.outdent();
        context.line("}");
    }

    private void renderStageAgent(AgentModel agent, RenderContext context) {
        if (agent == null) {
            return;
        }
        if ("any".equals(agent.getType())) {
            context.line("agent any");
            return;
        }
        context.line("agent {");
        context.indent();
        context.line("label " + GroovyStrings.quote(agent.getLabel()));
        context.outdent();
        context.line("}");
    }

    private void renderWhen(WhenModel when, RenderContext context) {
        if (when == null) {
            return;
        }
        context.line("when {");
        context.indent();
        if ("branch".equals(when.getType())) {
            context.line("branch " + GroovyStrings.quote(when.getPattern()));
        } else if ("environment".equals(when.getType())) {
            context.line("environment name: " + GroovyStrings.quote(when.getName())
                    + ", value: " + GroovyStrings.quote(when.getValue()));
        }
        context.outdent();
        context.line("}");
    }

    private void renderPost(PostModel post, RenderContext context) {
        context.line("post {");
        context.indent();
        for (String condition : POST_ORDER) {
            List<StepModel> steps = post.getSteps(condition);
            if (!steps.isEmpty()) {
                context.line(condition + " {");
                context.indent();
                renderSteps(steps, context);
                context.outdent();
                context.line("}");
            }
        }
        context.outdent();
        context.line("}");
    }

    private static boolean hasPostSteps(PostModel post) {
        for (List<StepModel> steps : post.getStepsByCondition().values()) {
            if (!steps.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private void renderSteps(List<StepModel> steps, RenderContext context) {
        for (StepModel step : steps) {
            stepRenderers.render(step, context);
        }
    }

    private static String description(ParameterModel parameter) {
        return parameter.getDescription() == null ? "" : parameter.getDescription();
    }

    private static String textOrDefault(JsonNode node, String defaultValue) {
        return node == null || node.isNull() ? defaultValue : node.asText();
    }

    private static boolean booleanOrDefault(JsonNode node, boolean defaultValue) {
        return node == null || node.isNull() ? defaultValue : node.asBoolean(defaultValue);
    }
}
