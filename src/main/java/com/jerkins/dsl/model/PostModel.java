package com.jerkins.dsl.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class PostModel {
    private final Map<String, List<StepModel>> stepsByCondition;

    public PostModel(Map<String, List<StepModel>> stepsByCondition) {
        Map<String, List<StepModel>> copy = new LinkedHashMap<String, List<StepModel>>();
        for (Map.Entry<String, List<StepModel>> entry : stepsByCondition.entrySet()) {
            copy.put(entry.getKey(), Collections.unmodifiableList(new ArrayList<StepModel>(entry.getValue())));
        }
        this.stepsByCondition = Collections.unmodifiableMap(copy);
    }

    public List<StepModel> getSteps(String condition) {
        List<StepModel> steps = stepsByCondition.get(condition);
        return steps == null ? Collections.<StepModel>emptyList() : steps;
    }

    public Map<String, List<StepModel>> getStepsByCondition() {
        return stepsByCondition;
    }
}
