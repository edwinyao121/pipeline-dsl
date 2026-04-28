package com.jerkins.dsl.render;

import com.fasterxml.jackson.databind.JsonNode;
import com.jerkins.dsl.model.StepModel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class StepRendererRegistry {
    private final Map<String, StepRenderer> renderers = new LinkedHashMap<String, StepRenderer>();

    public StepRendererRegistry() {
        register("echo", new StepRenderer() {
            public void render(StepModel step, RenderContext context) {
                context.line("echo " + GroovyStrings.quote(text(step, "message")));
            }
        });
        register("shell", new StepRenderer() {
            public void render(StepModel step, RenderContext context) {
                context.line("sh " + GroovyStrings.quote(text(step, "command")));
            }
        });
        register("bat", new StepRenderer() {
            public void render(StepModel step, RenderContext context) {
                context.line("bat " + GroovyStrings.quote(text(step, "command")));
            }
        });
        register("checkoutCode", new StepRenderer() {
            public void render(StepModel step, RenderContext context) {
                List<String> arguments = new ArrayList<String>();
                arguments.add("branch: " + GroovyStrings.quote(text(step, "branch")));
                if (hasText(step, "credentialId")) {
                    arguments.add("credentialsId: " + GroovyStrings.quote(text(step, "credentialId")));
                }
                arguments.add("url: " + GroovyStrings.quote(text(step, "repoUrl")));
                context.line("git " + join(arguments, ", "));
            }
        });
        register("mavenBuild", new StepRenderer() {
            public void render(StepModel step, RenderContext context) {
                String command = "mvn " + text(step, "goals");
                if (booleanValue(step, "skipTests")) {
                    command = command + " -DskipTests";
                }
                if (!hasText(step, "jdk") && !hasText(step, "maven")) {
                    context.line("sh " + GroovyStrings.quote(command));
                    return;
                }

                context.line("withEnv([");
                context.indent();
                List<String> envEntries = toolEnvironment(step);
                for (int i = 0; i < envEntries.size(); i++) {
                    String suffix = i == envEntries.size() - 1 ? "" : ",";
                    context.line(envEntries.get(i) + suffix);
                }
                context.outdent();
                context.line("]) {");
                context.indent();
                context.line("sh " + GroovyStrings.quote(command));
                context.outdent();
                context.line("}");
            }
        });
    }

    public void register(String type, StepRenderer renderer) {
        renderers.put(type, renderer);
    }

    public void render(StepModel step, RenderContext context) {
        StepRenderer renderer = renderers.get(step.getType());
        if (renderer == null) {
            throw new IllegalArgumentException("Unsupported step type: " + step.getType());
        }
        renderer.render(step, context);
    }

    private static List<String> toolEnvironment(StepModel step) {
        List<String> entries = new ArrayList<String>();
        if (hasText(step, "jdk")) {
            String jdk = GroovyStrings.singleQuote(text(step, "jdk"));
            entries.add(GroovyStrings.doubleQuote("JAVA_HOME=${tool " + jdk + "}"));
            entries.add(GroovyStrings.doubleQuote("PATH+JDK=${tool " + jdk + "}/bin"));
        }
        if (hasText(step, "maven")) {
            String maven = GroovyStrings.singleQuote(text(step, "maven"));
            entries.add(GroovyStrings.doubleQuote("PATH+MAVEN=${tool " + maven + "}/bin"));
        }
        return entries;
    }

    private static boolean hasText(StepModel step, String field) {
        JsonNode value = step.getField(field);
        return value != null && value.isTextual() && !value.asText().trim().isEmpty();
    }

    private static boolean booleanValue(StepModel step, String field) {
        JsonNode value = step.getField(field);
        return value != null && value.isBoolean() && value.asBoolean();
    }

    private static String text(StepModel step, String field) {
        JsonNode value = step.getField(field);
        return value == null || value.isNull() ? "" : value.asText();
    }

    private static String join(List<String> values, String delimiter) {
        StringBuilder joined = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                joined.append(delimiter);
            }
            joined.append(values.get(i));
        }
        return joined.toString();
    }
}
