package com.jerkins.dsl.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class PipelineModel {
    private final String name;
    private final AgentModel agent;
    private final List<ParameterModel> parameters;
    private final List<EnvironmentModel> environment;
    private final List<StageModel> stages;
    private final PostModel post;

    public PipelineModel(String name, AgentModel agent, List<ParameterModel> parameters,
            List<EnvironmentModel> environment, List<StageModel> stages, PostModel post) {
        this.name = name;
        this.agent = agent;
        this.parameters = Collections.unmodifiableList(new ArrayList<ParameterModel>(parameters));
        this.environment = Collections.unmodifiableList(new ArrayList<EnvironmentModel>(environment));
        this.stages = Collections.unmodifiableList(new ArrayList<StageModel>(stages));
        this.post = post;
    }

    public String getName() {
        return name;
    }

    public AgentModel getAgent() {
        return agent;
    }

    public List<ParameterModel> getParameters() {
        return parameters;
    }

    public List<EnvironmentModel> getEnvironment() {
        return environment;
    }

    public List<StageModel> getStages() {
        return stages;
    }

    public PostModel getPost() {
        return post;
    }
}
