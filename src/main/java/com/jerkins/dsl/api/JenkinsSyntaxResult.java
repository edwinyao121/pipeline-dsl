package com.jerkins.dsl.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class JenkinsSyntaxResult {
    private final boolean valid;
    private final List<String> messages;

    private JenkinsSyntaxResult(boolean valid, List<String> messages) {
        this.valid = valid;
        this.messages = Collections.unmodifiableList(new ArrayList<String>(messages));
    }

    public static JenkinsSyntaxResult passed() {
        return new JenkinsSyntaxResult(true, Collections.<String>emptyList());
    }

    public static JenkinsSyntaxResult failed(List<String> messages) {
        return new JenkinsSyntaxResult(false, messages);
    }

    public boolean isValid() {
        return valid;
    }

    public List<String> getMessages() {
        return messages;
    }
}
