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
                if (hasText(step, "outputVariable")) {
                    context.line("script {");
                    context.indent();
                    context.line("env." + text(step, "outputVariable") + " = sh(script: "
                            + GroovyStrings.quote(text(step, "command")) + ", returnStdout: true).trim()");
                    context.outdent();
                    context.line("}");
                    return;
                }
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
        register("npmBuild", new StepRenderer() {
            public void render(StepModel step, RenderContext context) {
                if (booleanValue(step, "install")) {
                    context.line("sh " + GroovyStrings.quote(packageManager(step) + " ci"));
                }
                context.line("sh " + GroovyStrings.quote(packageManager(step) + " run " + text(step, "script")));
            }
        });
        register("dockerBuild", new StepRenderer() {
            public void render(StepModel step, RenderContext context) {
                String image = imageWithTag(step);
                String command = "docker build -t " + image;
                if (hasText(step, "dockerfile")) {
                    command = command + " -f " + text(step, "dockerfile");
                }
                command = command + " " + text(step, "context");
                context.line("sh " + GroovyStrings.quote(command));
            }
        });
        register("dockerPush", new StepRenderer() {
            public void render(StepModel step, RenderContext context) {
                if (hasText(step, "credentialId")) {
                    context.line("withDockerRegistry(credentialsId: " + GroovyStrings.quote(text(step, "credentialId")) + ") {");
                    context.indent();
                    context.line("sh " + GroovyStrings.quote("docker push " + imageWithTag(step)));
                    context.outdent();
                    context.line("}");
                    return;
                }
                context.line("sh " + GroovyStrings.quote("docker push " + imageWithTag(step)));
            }
        });
        register("archiveArtifacts", new StepRenderer() {
            public void render(StepModel step, RenderContext context) {
                context.line("archiveArtifacts artifacts: " + GroovyStrings.quote(text(step, "artifacts"))
                        + ", fingerprint: " + booleanValue(step, "fingerprint"));
            }
        });
        register("junitReport", new StepRenderer() {
            public void render(StepModel step, RenderContext context) {
                context.line("junit testResults: " + GroovyStrings.quote(text(step, "testResults"))
                        + ", allowEmptyResults: " + booleanValue(step, "allowEmptyResults"));
            }
        });
        register("manualApproval", new StepRenderer() {
            public void render(StepModel step, RenderContext context) {
                if (intValue(step, "timeoutMinutes") > 0) {
                    context.line("timeout(time: " + intValue(step, "timeoutMinutes") + ", unit: 'MINUTES') {");
                    context.indent();
                    renderInput(step, context);
                    context.outdent();
                    context.line("}");
                    return;
                }
                renderInput(step, context);
            }
        });
        register("k8sDeploy", new StepRenderer() {
            public void render(StepModel step, RenderContext context) {
                context.line("withCredentials([file(credentialsId: " + GroovyStrings.quote(text(step, "kubeConfigId"))
                        + ", variable: 'KUBECONFIG')]) {");
                context.indent();
                String command = "kubectl";
                if (hasText(step, "clusterContext")) {
                    command = command + " --context " + text(step, "clusterContext");
                }
                command = command + " --namespace " + text(step, "namespace") + " apply -f " + text(step, "manifest");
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

    private static void renderInput(StepModel step, RenderContext context) {
        String line = "input message: " + GroovyStrings.quote(text(step, "message"));
        if (hasText(step, "submitter")) {
            line = line + ", submitter: " + GroovyStrings.quote(text(step, "submitter"));
        }
        context.line(line);
    }

    private static String imageWithTag(StepModel step) {
        if (hasText(step, "tag")) {
            return text(step, "image") + ":" + text(step, "tag");
        }
        return text(step, "image");
    }

    private static String packageManager(StepModel step) {
        if (hasText(step, "packageManager")) {
            return text(step, "packageManager");
        }
        return "npm";
    }

    private static boolean hasText(StepModel step, String field) {
        JsonNode value = step.getField(field);
        return value != null && value.isTextual() && !value.asText().trim().isEmpty();
    }

    private static boolean booleanValue(StepModel step, String field) {
        JsonNode value = step.getField(field);
        return value != null && value.isBoolean() && value.asBoolean();
    }

    private static int intValue(StepModel step, String field) {
        JsonNode value = step.getField(field);
        return value != null && value.isInt() ? value.asInt() : 0;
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
