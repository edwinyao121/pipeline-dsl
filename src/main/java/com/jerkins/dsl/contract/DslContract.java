package com.jerkins.dsl.contract;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

public final class DslContract {
    public static final String VERSION = "1.0";

    public static final Set<String> P0_AGENT_TYPES = orderedSet("any", "label", "none");
    public static final Set<String> P0_PARAMETER_TYPES = orderedSet("string", "choice", "boolean");
    public static final Set<String> P0_POST_CONDITIONS = orderedSet("success", "failure", "always");
    public static final Set<String> P0_STEP_TYPES = orderedSet("echo", "shell", "bat", "checkoutCode", "mavenBuild",
            "npmBuild", "dockerBuild", "dockerPush", "archiveArtifacts", "junitReport", "manualApproval", "k8sDeploy");
    public static final Set<String> WHEN_TYPES = orderedSet("branch", "environment");
    public static final Set<String> DEPLOY_TARGETS = orderedSet("dev", "test", "staging", "prod");

    public static final Set<String> P0_UNSUPPORTED_FEATURES = orderedSet();

    public static final Set<String> SEVERITIES = orderedSet("error", "warning");
    public static final Set<String> JENKINS_RESERVED_ENVIRONMENT_KEYS = orderedSet(
            "BUILD_NUMBER",
            "BUILD_ID",
            "BUILD_DISPLAY_NAME",
            "JOB_NAME",
            "JOB_BASE_NAME",
            "BUILD_TAG",
            "EXECUTOR_NUMBER",
            "NODE_NAME",
            "NODE_LABELS",
            "WORKSPACE",
            "JENKINS_HOME",
            "JENKINS_URL",
            "BUILD_URL",
            "JOB_URL"
    );
    public static final Set<String> DANGEROUS_COMMAND_FRAGMENTS = orderedSet(
            "rm -rf /",
            "shutdown",
            "reboot",
            "mkfs",
            "dd if=",
            ":(){:|:&};:"
    );

    public static final Map<String, String> ERROR_CODES = errorCodes();
    public static final Map<String, Set<String>> P0_STEP_REQUIRED_FIELDS = stepRequiredFields();
    public static final Map<String, Set<String>> P0_STEP_OPTIONAL_FIELDS = stepOptionalFields();

    private DslContract() {
    }

    private static Map<String, String> errorCodes() {
        Map<String, String> codes = new LinkedHashMap<String, String>();
        codes.put("REQUIRED", "Required field is missing or blank.");
        codes.put("INVALID_TYPE", "Field value type does not match the DSL contract.");
        codes.put("INVALID_ENUM", "Field value is outside the supported enum.");
        codes.put("UNSUPPORTED_VERSION", "DSL version is not supported.");
        codes.put("UNSUPPORTED_FEATURE", "Feature is explicitly outside P0 scope.");
        codes.put("AGENT_REQUIRED", "Executable stage requires an agent when pipeline agent is none.");
        codes.put("NESTED_PARALLEL_UNSUPPORTED", "parallel stages support one level only.");
        codes.put("PERMISSION_DENIED", "User is not allowed to use the requested resource or action.");
        codes.put("NOT_FOUND", "Requested saved DSL was not found.");
        codes.put("JENKINS_VALIDATION_FAILED", "Jenkins Declarative Pipeline syntax validation failed.");
        codes.put("JENKINS_VALIDATION_TIMEOUT", "Jenkins syntax validation timed out.");
        codes.put("JENKINS_AUTH_FAILED", "Jenkins authentication failed.");
        codes.put("JENKINS_UNAVAILABLE", "Jenkins service is unavailable.");
        codes.put("UNKNOWN_FIELD", "Field is not defined by the DSL contract.");
        codes.put("UNKNOWN_STEP", "Step type is not registered in the P0 whitelist.");
        codes.put("DUPLICATE_NAME", "Name must be unique within its sibling collection.");
        codes.put("EMPTY_ARRAY", "Array must contain at least one item.");
        codes.put("INVALID_VARIABLE_REFERENCE", "Variable reference is outside the controlled expression format.");
        codes.put("INVALID_VARIABLE_NAME", "Variable name is outside the supported environment variable format.");
        codes.put("DANGEROUS_COMMAND", "Shell or bat command contains a high-risk command fragment.");
        codes.put("RESERVED_ENVIRONMENT_KEY", "Environment key attempts to override a Jenkins reserved variable.");
        codes.put("GROOVY_INJECTION_RISK", "String appears to contain arbitrary Groovy/script structure.");
        codes.put("BEST_PRACTICE_WARNING", "Input is valid but may produce an unsafe or fragile pipeline.");
        codes.put("MUTUALLY_EXCLUSIVE_FIELDS", "Fields cannot be used together.");
        codes.put("INVALID_NUMBER", "Number value is outside the supported range.");
        codes.put("PROD_DEPLOY_REQUIRES_APPROVAL", "Explicit production deployment requires manual approval.");
        return Collections.unmodifiableMap(codes);
    }

    private static Map<String, Set<String>> stepRequiredFields() {
        Map<String, Set<String>> fields = new LinkedHashMap<String, Set<String>>();
        fields.put("echo", orderedSet("message"));
        fields.put("shell", orderedSet("command"));
        fields.put("bat", orderedSet("command"));
        fields.put("checkoutCode", orderedSet("repoUrl", "branch"));
        fields.put("mavenBuild", orderedSet("goals"));
        fields.put("npmBuild", orderedSet("script"));
        fields.put("dockerBuild", orderedSet("image", "context"));
        fields.put("dockerPush", orderedSet("image"));
        fields.put("archiveArtifacts", orderedSet("artifacts"));
        fields.put("junitReport", orderedSet("testResults"));
        fields.put("manualApproval", orderedSet("message"));
        fields.put("k8sDeploy", orderedSet("kubeConfigId", "namespace", "manifest", "deployTarget"));
        return Collections.unmodifiableMap(fields);
    }

    private static Map<String, Set<String>> stepOptionalFields() {
        Map<String, Set<String>> fields = new LinkedHashMap<String, Set<String>>();
        fields.put("echo", orderedSet());
        fields.put("shell", orderedSet("outputVariable"));
        fields.put("bat", orderedSet());
        fields.put("checkoutCode", orderedSet("credentialId"));
        fields.put("mavenBuild", orderedSet("jdk", "maven", "skipTests"));
        fields.put("npmBuild", orderedSet("packageManager", "install"));
        fields.put("dockerBuild", orderedSet("dockerfile", "tag"));
        fields.put("dockerPush", orderedSet("tag", "credentialId"));
        fields.put("archiveArtifacts", orderedSet("fingerprint", "allowEmptyArchive"));
        fields.put("junitReport", orderedSet("allowEmptyResults"));
        fields.put("manualApproval", orderedSet("submitter", "timeoutMinutes"));
        fields.put("k8sDeploy", orderedSet("clusterContext"));
        return Collections.unmodifiableMap(fields);
    }

    private static Set<String> orderedSet(String... values) {
        return Collections.unmodifiableSet(new LinkedHashSet<String>(Arrays.asList(values)));
    }
}
