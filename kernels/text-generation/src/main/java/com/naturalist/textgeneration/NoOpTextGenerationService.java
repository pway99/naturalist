package com.naturalist.textgeneration;

import com.naturalist.observability.Level;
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
        // a call reaching the default is a wiring defect: counted before it fails
        observer.refused("generate", "textGenerationConfigured").observe(Level.WARN);
        throw new UnsupportedOperationException(
                "TextGenerationService is not wired — configure an adapter.");
    }
}
