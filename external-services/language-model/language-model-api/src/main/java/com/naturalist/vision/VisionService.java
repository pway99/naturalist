package com.naturalist.vision;

/**
 * Vendor-neutral port for vision-based identification. Domain code calls this
 * interface; the Anthropic adapter (or any future provider) implements it.
 * The providers' clients sit beside this API in {@code external-services/language-model}.
 */
public interface VisionService {

    /**
     * Asks the model {@code userPrompt} about {@code image}, under {@code systemPrompt}, and returns the multi-turn
     * {@link VisionExchange}. The words are the caller's: an adapter adds none of its own. Single-turn callers read
     * {@link VisionExchange#result()}; a caller wanting a second turn continues via {@link VisionExchange#respond}.
     *
     * @throws UnreadableImageException when the image's bytes do not decode, before any model call
     *         (counted by the implementation; a caller answers it as a bad photo)
     */
    VisionExchange identify(Image image, ToolSchema tool, String systemPrompt, String userPrompt);
}
