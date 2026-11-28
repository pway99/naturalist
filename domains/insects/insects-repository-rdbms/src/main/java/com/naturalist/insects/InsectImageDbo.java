package com.naturalist.insects;

import com.naturalist.ddd.NamedValues;
import com.naturalist.data.FileName;
import com.naturalist.ddd.Enums;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismImage;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;
import com.naturalist.taxonomy.LinealRank;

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
    String resourceName;
    String observationId;  // nullable

    private static final Observer observer = Observer.forClass(InsectImageDbo.class);

    static InsectImageDbo from(OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image) {
        observer.arguments("from", i -> i
                .namedEntity(image, "image"))
                .throwWhenInvalid();
        InsectImageDbo d = new InsectImageDbo();
        d.id = image.id().value().toString();
        d.parentRank = image.parentName().rank().name();
        d.parentName = image.parentName().value();
        d.dateAdded = image.dateAdded();
        d.resourceName = image.resourceName().value();
        d.observationId = image.observationId() == null ? null : image.observationId().value().toString();
        return d;
    }

    OrganismImage<InsectImageId, InsectObservationId, InsectRankName> toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new OrganismImage<>(
                NamedValues.read(InsectImageId.class, id),
                parentRankName(),
                dateAdded,
                FileName.of(resourceName),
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

    /**
     * The parent's typed name, or null when {@code parentRank} names no rank {@link InsectRankName}
     * accepts. Never throws: an invalid slug is handed on inside the name for the consumer to observe.
     */
    private InsectRankName parentRankName() {
        LinealRank rank = Enums.named(LinealRank.class, parentRank);
        if (rank == null) return null;
        return switch (rank) {
            case ORDER -> InsectOrderName.of(parentName);
            case FAMILY -> InsectFamilyName.of(parentName);
            case GENUS -> InsectGenusName.of(parentName);
            case SPECIES -> InsectSpeciesName.of(parentName);
            case SUBSPECIES -> InsectSubspeciesName.of(parentName);
            case KINGDOM, PHYLUM, CLASS -> null;
        };
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(id, "id")
                .notBlank(parentRank, "parentRank")
                .maxLength(parentRank, 16, "parentRank")
                .isTrue(isInsectRank(parentRank), "isInsectRank")
                .kebabFormat(parentName, "parentName")
                .maxLength(parentName, 96, "parentName")
                .notNull(dateAdded, "dateAdded")
                .notBlank(resourceName, "resourceName")
                .maxLength(resourceName, 255, "resourceName")
                .isTrue(NamedValues.read(InsectImageId.class, id) != null, "idIsUuid")
                .whenNotNull(observationId, o -> o.isTrue(NamedValues.read(InsectObservationId.class, observationId) != null, "observationIdIsUuid"));
    }

    /** Whether {@code value} names one of the five ranks {@link InsectRankName} accepts; null does not. */
    private static boolean isInsectRank(String value) {
        return InsectRankName.isInsectRank(Enums.named(LinealRank.class, value));
    }
}
