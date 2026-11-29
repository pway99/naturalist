package com.naturalist.vision;

import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

/**
 * Default for tests and apps that don't wire vision. Throws on use —
 * vision is an explicit opt-in, not a silent degradation.
 */
public class NoOpVisionService implements VisionService {

    private static final Observer observer = Observer.forClass(NoOpVisionService.class);

    @Override
    public VisionExchange identify(Image image, ToolSchema tool, String systemPrompt) {
        // a call reaching the default is a wiring defect: counted before it fails
        observer.refused("identify", "visionConfigured").observe(Level.WARN);
        throw new UnsupportedOperationException(
                "VisionService is not configured: set naturalist.vision.provider=anthropic"
                        + " and supply the model-credential secret (see ADR-028).");
    }
}
