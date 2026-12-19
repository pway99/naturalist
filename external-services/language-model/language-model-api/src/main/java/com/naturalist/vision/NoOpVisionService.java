package com.naturalist.vision;

import com.naturalist.observability.Observer;

/**
 * Default for tests and apps that don't wire vision. Throws on use —
 * vision is an explicit opt-in, not a silent degradation.
 */
public class NoOpVisionService implements VisionService {

    private static final Observer observer = Observer.forClass(NoOpVisionService.class);

    @Override
    public VisionExchange identify(Image image, ToolSchema tool, String systemPrompt, String userPrompt) {
        // a call reaching the default is a wiring defect (the app was assembled wrong): refused at ERROR
        observer.refused("identify", "visionConfigured")
                .throwWhenInvalid(() -> new UnsupportedOperationException(
                        "VisionService is not configured: set naturalist.vision.provider=anthropic"
                                + " and supply the model-credential secret (see ADR-028)."));
        return null; // unreachable: refused always fails
    }
}
