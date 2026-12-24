package com.naturalist.identification;

import com.naturalist.catalog.EntityRef;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.ImageUpload;
import org.jspecify.annotations.Nullable;

/**
 * Use-case command: identifying whatever a naturalist photographed, and handing it to the domain that
 * keeps it.
 */
public interface IdentificationCommand {

    /** The longest "what should we identify?" text, after trimming. */
    int MAX_TARGET_LENGTH = 200;

    /** The longest typed location the model is told; a longer one is cut there. */
    int MAX_LOCATION_LENGTH = 200;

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
     * @throws UnreadablePhotoException when the model's reader cannot read the photo; nothing is stored or charged
     */
    IdentificationOutcome identify(ImageUpload upload, ImageMetadata metadata, NaturalistName naturalist,
                                   String target, @Nullable String notes, @Nullable GridCell area);

    /**
     * The catalogue rank for the EOL page a naturalist named, cataloguing it first when no receiver holds it yet.
     * No vision call, photo or staging. Read the page from the EOL import, check its rank is one the receivers
     * identify to, route it by its lineage; a rank the catalogue already holds is returned as it is, nothing charged
     * and no model called. Otherwise the naturalist must hold VISION ({@code visionEntitled}), and the receiver
     * prepares the rank (one text-generation call) and commits it. One unit of the identification budget is reserved
     * when the receiver is about to call the model, after its checks of the page: a page the receiver refuses on its
     * data is charged nothing.
     *
     * <p>Either way, every link in {@code links}, the EOL page included, is then cited for the landed rank with the
     * note "Cited by a naturalist's correction"; a citation that fails to write is counted and the rest proceed.
     *
     * @return the landed rank
     * @throws IdentificationRefused {@code UNKNOWN_PAGE}, {@code RANK_NOT_IDENTIFIABLE}, {@code NO_RECEIVER},
     *                               {@code NEEDS_VISION} or {@code BUDGET_EXHAUSTED}; nothing is written
     * @throws com.naturalist.exception.InvariantViolationException when the receiver refuses the page while
     *                               preparing or committing it (for example {@code growthHabitNamed},
     *                               {@code lifeCycleNamed}, {@code huntingStrategyNamed}, {@code pageRankReached},
     *                               {@code cataloguedFamily}, {@code cataloguedOrder}); nothing is written, and the
     *                               budget unit is spent only when the refusal comes after the model call (as
     *                               {@code growthHabitNamed} does)
     */
    EntityRef catalogue(NaturalistName naturalist, CorrectionLinks links, Boolean visionEntitled);
}
