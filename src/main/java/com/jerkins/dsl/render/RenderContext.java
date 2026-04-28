package com.jerkins.dsl.render;

public final class RenderContext {
    private static final String INDENT = "  ";
    private final StringBuilder output = new StringBuilder();
    private int indentLevel;

    public void line(String text) {
        for (int i = 0; i < indentLevel; i++) {
            output.append(INDENT);
        }
        output.append(text).append('\n');
    }

    public void blankLine() {
        output.append('\n');
    }

    public void indent() {
        indentLevel++;
    }

    public void outdent() {
        indentLevel--;
    }

    public String finish() {
        return output.toString();
    }
}
