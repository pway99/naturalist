package com.naturalist.identification;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.ReadModel;
import com.naturalist.ddd.ValueObject;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.photos.PhotoId;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.function.Consumer;

/**
 * One photo on an organism rank, as a {@link RankPhotoKeeper} reads it and keeps it.
 *
 * @param subject   the rank the photo is on
 * @param photo     the stored photo
 * @param dateAdded when the photo was added to the rank; it stays the same when the photo moves
 * @param sighted   what the photo's observation records, or null when the photo has no observation
 */
public record RankPhoto(EntityRef subject, PhotoId photo, Instant dateAdded, @Nullable Sighted sighted)
        implements ReadModel {

    /**
     * What the observation a rank photo sits under records. Grid area and the model's identification are not here:
     * they were recorded for one organism and never follow the photo.
     *
     * @param observedBy who observed it, and so who added the photo
     * @param observedOn when it was seen
     * @param location   where, if recorded
     * @param notes      the observer's notes, if any
     */
    public record Sighted(NaturalistName observedBy, Instant observedOn, @Nullable String location,
                          @Nullable String notes) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .entityName(observedBy, "observedBy")
                    .notNull(observedOn, "observedOn");
        }
    }

    /** The naturalist who added the photo, the one its observation names; null when it has no observation. */
    public @Nullable NaturalistName addedBy() {
        return sighted == null ? null : sighted.observedBy();
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(subject, "subject")
                .entityId(photo, "photo")
                .notNull(dateAdded, "dateAdded")
                .valueObjectOrNull(sighted, "sighted");
    }
}
