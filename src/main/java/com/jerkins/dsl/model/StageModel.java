package com.jerkins.dsl.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class StageModel {
    private final String name;
    private final String type;
    private final WhenModel when;
    private final List<StepModel> steps;
    private final PostModel post;

    public StageModel(String name, String type, WhenModel when, List<StepModel> steps, PostModel post) {
        this.name = name;
        this.type = type;
        this.when = when;
        this.steps = Collections.unmodifiableList(new ArrayList<StepModel>(steps));
        this.post = post;
    }

    public String getName() {
        return name;
    }

    public String getType() {
        return type;
    }

    public WhenModel getWhen() {
        return when;
    }

    public List<StepModel> getSteps() {
        return steps;
    }

    public PostModel getPost() {
        return post;
    }
}
