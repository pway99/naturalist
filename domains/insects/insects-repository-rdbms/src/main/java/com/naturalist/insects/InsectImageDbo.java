package com.naturalist.insects;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismImage;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;
import com.naturalist.photos.PhotoId;

import java.time.Instant;
import java.util.function.Consumer;

/**
 * Persistence view of an insect {@link OrganismImage} — a surrogate-UUID {@code Entity} keyed by
 * {@link InsectImageId}. Polymorphic {@link InsectRankName} parent stored as a {@code parent_rank}
 * discriminator + {@code parent_name} slug (no FK; up to 96 chars). {@code observationId} is a nullable
 * within-insects FK to {@code insect_observation}, stored as the uuid directly.
 */
@DboSchema(table = "insect_image", primaryKey = "id",
        foreignKeys = @Fk(columns = "observation_id", references = "insect_observation(id)"),
        entity = OrganismImage.class)
final class InsectImageDbo implements Dbo {
    String id;
    String parentRank;
    String parentName;
    Instant dateAdded;
    String photoId;        // the stored photo's UUID as text, a soft reference to the photos domain (no FK)
    String observationId;  // nullable

    private static final Observer observer = Observer.forClass(InsectImageDbo.class);

    static InsectImageDbo from(OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image) {
        observer.arguments("from", i -> i
                .namedEntity(image, "image"))
                .throwWhenInvalid();
        InsectImageDbo d = new InsectImageDbo();
        d.id = NamedValues.value(image.id()).toString();
        d.parentRank = image.parentName().rank().name();
        d.parentName = image.parentName().value();
        d.dateAdded = image.dateAdded();
        d.photoId = NamedValues.value(image.photo()).toString();
        d.observationId = image.observationId() == null ? null : NamedValues.value(image.observationId()).toString();
        return d;
    }

    OrganismImage<InsectImageId, InsectObservationId, InsectRankName> toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new OrganismImage<>(
                NamedValues.read(InsectImageId.class, id),
                InsectRankName.read(parentRank, parentName),
                dateAdded,
                NamedValues.read(PhotoId.class, photoId),
                linkedObservation());
    }

    /**
     * The photo's observation, or null when the column is null (an owner-less catalog photo). A link that does not
     * read as an id maps to an id holding null, so the image stays invalid for its consumer rather than reading as
     * one that was never linked.
     */
    private InsectObservationId linkedObservation() {
        if (observationId == null) {
            return null;
        }
        InsectObservationId read = NamedValues.read(InsectObservationId.class, observationId);
        return read != null ? read : InsectObservationId.of(null);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(id, "id")
                .notBlank(parentRank, "parentRank")
                .maxLength(parentRank, 16, "parentRank")
                .isTrue(InsectRankName.read(parentRank, parentName) != null, "isInsectRank")
                .kebabFormat(parentName, "parentName")
                .maxLength(parentName, 96, "parentName")
                .notNull(dateAdded, "dateAdded")
                .isTrue(NamedValues.read(PhotoId.class, photoId) != null, "photoId")
                .isTrue(NamedValues.read(InsectImageId.class, id) != null, "idIsUuid")
                .whenNotNull(observationId, o -> o.isTrue(NamedValues.read(InsectObservationId.class, observationId) != null, "observationIdIsUuid"));
    }
}
