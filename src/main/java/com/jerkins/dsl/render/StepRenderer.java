package com.jerkins.dsl.render;

import com.jerkins.dsl.model.StepModel;

public interface StepRenderer {
    void render(StepModel step, RenderContext context);
}
