package com.jerkins.dsl.validation;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class StringRules {
    private static final Pattern VARIABLE_REFERENCE = Pattern.compile("\\$\\{([^}]+)}");
    private static final Pattern CONTROLLED_REFERENCE = Pattern.compile("(params|env)\\.[A-Za-z_][A-Za-z0-9_]*|[A-Z][A-Z0-9_]*");
    private static final Pattern ENV_VARIABLE_NAME = Pattern.compile("[A-Z][A-Z0-9_]{0,63}");

    private StringRules() {
    }

    static boolean hasOnlyControlledVariableReferences(String value) {
        Matcher matcher = VARIABLE_REFERENCE.matcher(value);
        while (matcher.find()) {
            if (!CONTROLLED_REFERENCE.matcher(matcher.group(1)).matches()) {
                return false;
            }
        }
        return !value.contains("${") || value.indexOf('}', value.indexOf("${")) > value.indexOf("${");
    }

    static boolean hasGroovyInjectionRisk(String value) {
        String normalized = value.toLowerCase();
        return normalized.contains("${new ")
                || normalized.contains("${evaluate(")
                || normalized.contains("${sh(")
                || normalized.contains("};")
                || normalized.contains("class ")
                || normalized.contains("def ");
    }

    static boolean isValidEnvVariableName(String value) {
        return value != null && ENV_VARIABLE_NAME.matcher(value).matches();
    }
}
