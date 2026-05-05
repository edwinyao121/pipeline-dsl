package com.jerkins.dsl.render;

import com.jerkins.dsl.model.DslModel;
import com.jerkins.dsl.model.DslParseResult;
import com.jerkins.dsl.model.DslParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JenkinsfileRendererTest {

    @Test
    void rendersMinimalPipelineSnapshot() throws IOException {
        DslModel model = parseValidResource("/dsl/samples/minimal-pipeline.json");

        String rendered = new JenkinsfileRenderer().render(model);

        assertEquals("pipeline {\n"
                + "  agent any\n"
                + "\n"
                + "  stages {\n"
                + "    stage('Prepare') {\n"
                + "      steps {\n"
                + "        echo 'start pipeline'\n"
                + "      }\n"
                + "    }\n"
                + "  }\n"
                + "\n"
                + "  post {\n"
                + "    always {\n"
                + "      echo 'pipeline finished'\n"
                + "    }\n"
                + "  }\n"
                + "}\n", rendered);
    }

    @Test
    void omitsEmptyOptionalTopLevelBlocks() {
        String json = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"minimal\",\"agent\":{\"type\":\"any\"},"
                + "\"parameters\":[],\"environment\":[],\"stages\":[{\"name\":\"Build\",\"type\":\"normal\","
                + "\"steps\":[{\"type\":\"echo\",\"message\":\"hello\"}]}],\"post\":{}}}";

        String rendered = new JenkinsfileRenderer().render(parseValid(json));

        assertEquals(-1, rendered.indexOf("  parameters {\n"));
        assertEquals(-1, rendered.indexOf("  environment {\n"));
        assertEquals(-1, rendered.indexOf("  post {\n"));
    }

    @Test
    void rendersJavaMavenPipelineSnapshot() throws IOException {
        DslModel model = parseValidResource("/dsl/samples/java-maven-pipeline.json");

        String rendered = new JenkinsfileRenderer().render(model);

        assertEquals("pipeline {\n"
                + "  agent {\n"
                + "    label 'linux && maven'\n"
                + "  }\n"
                + "\n"
                + "  parameters {\n"
                + "    string(name: 'BRANCH', defaultValue: 'main', description: 'Git branch')\n"
                + "    choice(name: 'BUILD_PROFILE', choices: ['dev', 'test', 'prod'], description: 'Build profile')\n"
                + "    booleanParam(name: 'SKIP_TESTS', defaultValue: true, description: 'Skip unit tests')\n"
                + "  }\n"
                + "\n"
                + "  environment {\n"
                + "    APP_NAME = 'demo-app'\n"
                + "    MAVEN_OPTS = '-Xmx1024m'\n"
                + "  }\n"
                + "\n"
                + "  stages {\n"
                + "    stage('Checkout') {\n"
                + "      steps {\n"
                + "        git branch: \"${params.BRANCH}\", credentialsId: 'git-token', url: 'https://git.example.com/demo/demo-app.git'\n"
                + "      }\n"
                + "    }\n"
                + "\n"
                + "    stage('Build') {\n"
                + "      steps {\n"
                + "        withEnv([\n"
                + "          \"JAVA_HOME=${tool 'jdk17'}\",\n"
                + "          \"PATH+JDK=${tool 'jdk17'}/bin\",\n"
                + "          \"PATH+MAVEN=${tool 'maven3.8'}/bin\"\n"
                + "        ]) {\n"
                + "          sh 'mvn clean package -DskipTests'\n"
                + "        }\n"
                + "      }\n"
                + "    }\n"
                + "\n"
                + "    stage('Verify') {\n"
                + "      steps {\n"
                + "        sh 'ls -lh target'\n"
                + "      }\n"
                + "    }\n"
                + "  }\n"
                + "\n"
                + "  post {\n"
                + "    success {\n"
                + "      echo 'build success'\n"
                + "    }\n"
                + "    failure {\n"
                + "      echo 'build failed'\n"
                + "    }\n"
                + "    always {\n"
                + "      echo 'build finished'\n"
                + "    }\n"
                + "  }\n"
                + "}\n", rendered);
    }

    @Test
    void rendersEachP0StepFormat() {
        String json = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"steps\",\"agent\":{\"type\":\"any\"},\"stages\":[{\"name\":\"Steps\",\"type\":\"normal\",\"steps\":["
                + "{\"type\":\"echo\",\"message\":\"hello\"},"
                + "{\"type\":\"shell\",\"command\":\"npm test\"},"
                + "{\"type\":\"bat\",\"command\":\"gradlew.bat test\"},"
                + "{\"type\":\"checkoutCode\",\"repoUrl\":\"https://git.example.com/acme/app.git\",\"branch\":\"main\"},"
                + "{\"type\":\"mavenBuild\",\"goals\":\"clean verify\",\"skipTests\":false}"
                + "]}]}}";

        String rendered = new JenkinsfileRenderer().render(parseValid(json));

        assertTrue(rendered.contains("        echo 'hello'\n"));
        assertTrue(rendered.contains("        sh 'npm test'\n"));
        assertTrue(rendered.contains("        bat 'gradlew.bat test'\n"));
        assertTrue(rendered.contains("        git branch: 'main', url: 'https://git.example.com/acme/app.git'\n"));
        assertTrue(rendered.contains("        sh 'mvn clean verify'\n"));
    }

    @Test
    void rendersShellOutputVariableAsScriptReturnStdoutAssignment() {
        String json = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"shell-output\",\"agent\":{\"type\":\"any\"},\"stages\":[{\"name\":\"Capture\",\"type\":\"normal\",\"steps\":["
                + "{\"type\":\"shell\",\"command\":\"curl -fsSL ${params.VERSION_URL}\",\"outputVariable\":\"APP_VERSION\"},"
                + "{\"type\":\"shell\",\"command\":\"echo done\"}"
                + "]}]}}";

        String rendered = new JenkinsfileRenderer().render(parseValid(json));

        assertTrue(rendered.contains("        script {\n"));
        assertTrue(rendered.contains("          env.APP_VERSION = sh(script: \"curl -fsSL ${params.VERSION_URL}\", returnStdout: true).trim()\n"));
        assertTrue(rendered.contains("        }\n"));
        assertTrue(rendered.contains("        sh 'echo done'\n"));
    }

    @Test
    void rendersPhase4EnvironmentWhenAndP1Steps() throws IOException {
        DslModel model = parseValidResource("/dsl/samples/java-release-pipeline.json");

        String rendered = new JenkinsfileRenderer().render(model);

        assertTrue(rendered.contains("    DOCKER_TOKEN = credentials('docker-token')\n"));
        assertTrue(rendered.contains("      when {\n        branch 'main'\n      }\n"));
        assertTrue(rendered.contains("        sh 'npm ci'\n"));
        assertTrue(rendered.contains("        sh 'npm run build'\n"));
        assertTrue(rendered.contains("        sh \"docker build -t registry.example.com/demo/demo-app:${params.VERSION} -f Dockerfile .\"\n"));
        assertTrue(rendered.contains("        withDockerRegistry(credentialsId: 'docker-token') {\n"));
        assertTrue(rendered.contains("          sh \"docker push registry.example.com/demo/demo-app:${params.VERSION}\"\n"));
        assertTrue(rendered.contains("        archiveArtifacts artifacts: 'target/*.jar', fingerprint: true\n"));
        assertTrue(rendered.contains("        junit testResults: 'target/surefire-reports/*.xml', allowEmptyResults: false\n"));
        assertTrue(rendered.contains("        timeout(time: 30, unit: 'MINUTES') {\n"));
        assertTrue(rendered.contains("          input message: 'Approve production deploy?', submitter: 'ops-team'\n"));
        assertTrue(rendered.contains("        withCredentials([file(credentialsId: 'prod-kubeconfig', variable: 'KUBECONFIG')]) {\n"));
        assertTrue(rendered.contains("          sh 'kubectl --context prod-cluster --namespace demo-prod apply -f k8s/deployment.yaml'\n"));
    }

    @Test
    void escapesStringsAndKeepsControlledReferencesInterpolated() {
        String json = "{\"version\":\"1.0\",\"pipeline\":{\"name\":\"escaping\",\"agent\":{\"type\":\"label\",\"label\":\"linux 'fast'\"},\"environment\":[{\"key\":\"MSG\",\"value\":\"hello ${BUILD_NUMBER}\"}],\"stages\":[{\"name\":\"Quote ' Stage\",\"type\":\"normal\",\"steps\":["
                + "{\"type\":\"echo\",\"message\":\"single ' double \\\" slash \\\\ newline\\ntext\"},"
                + "{\"type\":\"shell\",\"command\":\"echo ${env.MSG}\"}"
                + "]}]}}";

        String rendered = new JenkinsfileRenderer().render(parseValid(json));

        assertTrue(rendered.contains("    label 'linux \\'fast\\''\n"));
        assertTrue(rendered.contains("    MSG = \"hello ${BUILD_NUMBER}\"\n"));
        assertTrue(rendered.contains("    stage('Quote \\' Stage') {\n"));
        assertTrue(rendered.contains("        echo 'single \\' double \" slash \\\\ newline\\ntext'\n"));
        assertTrue(rendered.contains("        sh \"echo ${env.MSG}\"\n"));
    }

    @Test
    void renderIsStableAndUsesLfWithFinalNewline() throws IOException {
        DslModel model = parseValidResource("/dsl/samples/java-maven-pipeline.json");
        JenkinsfileRenderer renderer = new JenkinsfileRenderer();

        String first = renderer.render(model);
        String second = renderer.render(model);

        assertEquals(first, second);
        assertTrue(first.endsWith("\n"));
        assertEquals(-1, first.indexOf("\r"));
    }

    @Test
    void rendersDocumentationExamplesToExpectedJenkinsfiles() throws IOException {
        assertExampleSnapshot("minimal-example");
        assertExampleSnapshot("agent-any-example");
        assertExampleSnapshot("agent-label-example");
        assertExampleSnapshot("parameters-example");
        assertExampleSnapshot("simple-p0-example");
        assertExampleSnapshot("post-all-example");
        assertExampleSnapshot("environment-example");
        assertExampleSnapshot("all-steps-example");
        assertExampleSnapshot("when-branch-example");
        assertExampleSnapshot("when-environment-example");
        assertExampleSnapshot("complete-example");
        assertExampleSnapshot("parallel-example");
    }

    private static DslModel parseValid(String json) {
        DslParseResult parsed = new DslParser().parse(json);
        assertTrue(parsed.getValidationResult().isValid(), parsed.getValidationResult().getIssues().toString());
        assertNotNull(parsed.getModel());
        return parsed.getModel();
    }

    private static void assertExampleSnapshot(String name) throws IOException {
        String json = readWorkspaceFile("docs/test/example/" + name + ".json");
        String expected = normalizeLf(readWorkspaceFile("docs/test/example/" + name + ".Jenkinsfile"));

        String rendered = new JenkinsfileRenderer().render(parseValid(json));

        assertEquals(expected, rendered, name);
    }

    private static DslModel parseValidResource(String path) throws IOException {
        return parseValid(readResource(path));
    }

    private static String readResource(String path) throws IOException {
        InputStream input = JenkinsfileRendererTest.class.getResourceAsStream(path);
        assertNotNull(input, path);
        try {
            byte[] bytes = new byte[input.available()];
            int count = input.read(bytes);
            return new String(bytes, 0, count, "UTF-8");
        } finally {
            input.close();
        }
    }

    private static String readWorkspaceFile(String path) throws IOException {
        byte[] bytes = Files.readAllBytes(Paths.get(path));
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static String normalizeLf(String value) {
        return value.replace("\r\n", "\n");
    }
}
