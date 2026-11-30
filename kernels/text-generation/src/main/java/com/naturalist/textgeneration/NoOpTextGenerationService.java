package com.naturalist.textgeneration;

import com.naturalist.observability.Observer;
import com.naturalist.vision.ToolResult;
import com.naturalist.vision.ToolSchema;

/**
 * Default no-op implementation for unit tests and unwired composition roots.
 */
public class NoOpTextGenerationService implements TextGenerationService {

    private static final Observer observer = Observer.forClass(NoOpTextGenerationService.class);

    @Override
    public ToolResult generate(ToolSchema tool, String systemPrompt, String userPrompt) {
        // a call reaching the default is a wiring defect (the app was assembled wrong): refused at ERROR
        observer.refused("generate", "textGenerationConfigured")
                .throwWhenInvalid(() -> new UnsupportedOperationException(
                        "TextGenerationService is not wired — configure an adapter."));
        return null; // unreachable: refused always fails
    }
}
