package com.jerkins.dsl.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class StageModel {
    private final String name;
    private final String type;
    private final List<StepModel> steps;
    private final PostModel post;

    public StageModel(String name, String type, List<StepModel> steps, PostModel post) {
        this.name = name;
        this.type = type;
        this.steps = Collections.unmodifiableList(new ArrayList<StepModel>(steps));
        this.post = post;
    }

    public String getName() {
        return name;
    }

    public String getType() {
        return type;
    }

    public List<StepModel> getSteps() {
        return steps;
    }

    public PostModel getPost() {
        return post;
    }
}
