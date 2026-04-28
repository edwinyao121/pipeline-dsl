package com.jerkins.dsl.render;

final class GroovyStrings {
    private GroovyStrings() {
    }

    static String quote(String value) {
        if (containsControlledReference(value)) {
            return doubleQuote(value);
        }
        return singleQuote(value);
    }

    static String singleQuote(String value) {
        return "'" + escapeSingle(value) + "'";
    }

    static String doubleQuote(String value) {
        return "\"" + escapeDouble(value) + "\"";
    }

    private static boolean containsControlledReference(String value) {
        return value != null && value.contains("${");
    }

    private static String escapeSingle(String value) {
        StringBuilder escaped = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '\\') {
                escaped.append("\\\\");
            } else if (ch == '\'') {
                escaped.append("\\'");
            } else if (ch == '\n') {
                escaped.append("\\n");
            } else if (ch == '\r') {
                escaped.append("\\r");
            } else {
                escaped.append(ch);
            }
        }
        return escaped.toString();
    }

    private static String escapeDouble(String value) {
        StringBuilder escaped = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '\\') {
                escaped.append("\\\\");
            } else if (ch == '"') {
                escaped.append("\\\"");
            } else if (ch == '\n') {
                escaped.append("\\n");
            } else if (ch == '\r') {
                escaped.append("\\r");
            } else {
                escaped.append(ch);
            }
        }
        return escaped.toString();
    }
}
