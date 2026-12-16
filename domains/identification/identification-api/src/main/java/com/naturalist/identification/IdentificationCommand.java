package com.naturalist.identification;

import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.ImageUpload;
import com.naturalist.vision.ImageMetadata;
import org.jspecify.annotations.Nullable;

/**
 * Use-case command: identifying whatever a naturalist photographed, and handing it to the domain that
 * keeps it.
 */
public interface IdentificationCommand {

    /** The longest "what should we identify?" text, after trimming. */
    int MAX_TARGET_LENGTH = 200;

    /**
     * Rate gate, bulkhead, store the stripped photo in staging, reserve budget, one vision call, place with
     * EOL, route to a receiver, then hand it off. Only the identification is kept -- names and ranks; the photo
     * is deleted from staging when the call ends, kept, not kept or failed.
     *
     * <p>{@code target} is what to identify, 1 to {@link #MAX_TARGET_LENGTH} characters after trimming.
     * {@code area} is the cell the client already derived on the device; when null, the command derives it
     * from the upload's EXIF GPS before stripping.
     *
     * @throws IdentificationRefused for the gates (rate, budget, busy); nothing is stored
     */
    IdentificationOutcome identify(ImageUpload upload, ImageMetadata metadata, NaturalistName naturalist,
                                   String target, @Nullable String notes, @Nullable GridCell area);
}
