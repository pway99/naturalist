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

    /** What becomes of the photo once its answer is kept. */
    enum Keep {
        /** The receiving domain keeps the photo, in its own space, with the identification. */
        PHOTO,
        /** Only the identification is kept: ranks are written, the photo is deleted and never moved. */
        NAME_ONLY
    }

    /**
     * Rate gate, bulkhead, store the stripped photo in staging, reserve budget, one vision call, place with
     * EOL, route to a receiver, then hand it off. With {@link Keep#PHOTO} the photo is moved into the receiver's
     * space; with {@link Keep#NAME_ONLY} it is deleted from staging when the hand-off ends, kept or failed. A
     * reply that is not kept deletes the staged photo.
     *
     * <p>{@code target} is what to identify, 1 to {@link #MAX_TARGET_LENGTH} characters after trimming.
     * {@code area} is the cell the client already derived on the device; when null, the command derives it
     * from the upload's EXIF GPS before stripping.
     *
     * @throws IdentificationRefused for the gates (rate, budget, busy); nothing is stored
     */
    IdentificationOutcome identify(ImageUpload upload, ImageMetadata metadata, NaturalistName naturalist,
                                   String target, @Nullable String notes, @Nullable GridCell area, Keep keep);

    /** {@link #identify(ImageUpload, ImageMetadata, NaturalistName, String, String, GridCell, Keep)} keeping the photo. */
    default IdentificationOutcome identify(ImageUpload upload, ImageMetadata metadata, NaturalistName naturalist,
                                           String target, @Nullable String notes, @Nullable GridCell area) {
        return identify(upload, metadata, naturalist, target, notes, area, Keep.PHOTO);
    }
}
