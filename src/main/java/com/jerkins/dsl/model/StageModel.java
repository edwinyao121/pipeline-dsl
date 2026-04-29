package com.jerkins.dsl.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class StageModel {
    private final String name;
    private final String type;
    private final AgentModel agent;
    private final WhenModel when;
    private final List<StepModel> steps;
    private final List<StageModel> parallelStages;
    private final PostModel post;

    public StageModel(String name, String type, AgentModel agent, WhenModel when, List<StepModel> steps,
            List<StageModel> parallelStages, PostModel post) {
        this.name = name;
        this.type = type;
        this.agent = agent;
        this.when = when;
        this.steps = Collections.unmodifiableList(new ArrayList<StepModel>(steps));
        this.parallelStages = Collections.unmodifiableList(new ArrayList<StageModel>(parallelStages));
        this.post = post;
    }

    public String getName() {
        return name;
    }

    public String getType() {
        return type;
    }

    public AgentModel getAgent() {
        return agent;
    }

    public WhenModel getWhen() {
        return when;
    }

    public List<StepModel> getSteps() {
        return steps;
    }

    public List<StageModel> getParallelStages() {
        return parallelStages;
    }

    public PostModel getPost() {
        return post;
    }
}
