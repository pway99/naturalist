package com.naturalist.vertebrates;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.Enums;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismImage;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;
import com.naturalist.photos.PhotoId;
import com.naturalist.taxonomy.LinealRank;

import java.util.function.Consumer;

/**
 * Persistence view of a vertebrate {@link OrganismImage} — a surrogate-UUID {@code Entity} keyed by
 * {@link VertebrateImageId}. Its {@code parentName} is a polymorphic {@link VertebrateRankName} stored as a
 * {@code parent_rank} discriminator + {@code parent_name} slug (no FK — spans four rank tables) and
 * rebuilt through {@link VertebrateRankName#read}. {@code observationId} is a nullable within-vertebrates FK to {@code vertebrate_observation}
 * (a surrogate-UUID entity), stored as the uuid directly. Uuid columns travel as text with a
 * {@code ::uuid} cast (no MyBatis UUID handler).
 */
@DboSchema(table = "vertebrate_image", primaryKey = "id",
        foreignKeys = @Fk(columns = "observation_id", references = "vertebrate_observation(id)"),
        entity = OrganismImage.class)
final class VertebrateImageDbo implements Dbo {
    String id;             // the VertebrateImageId's UUID as text
    String parentRank;     // ORDER|FAMILY|GENUS|SPECIES
    String parentName;     // rank-name slug (polymorphic, no FK)
    java.time.Instant dateAdded;
    String photoId;        // the stored photo's UUID as text, a soft reference to the photos domain (no FK)
    String observationId;  // nullable FK to vertebrate_observation(id)

    private static final Observer observer = Observer.forClass(VertebrateImageDbo.class);

    static VertebrateImageDbo from(OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> img) {
        observer.arguments("from", i -> i
                .namedEntity(img, "img"))
                .throwWhenInvalid();
        VertebrateImageDbo d = new VertebrateImageDbo();
        d.id = NamedValues.value(img.id()).toString();
        d.parentRank = img.parentName().rank().name();
        d.parentName = img.parentName().value();
        d.dateAdded = img.dateAdded();
        d.photoId = NamedValues.value(img.photo()).toString();
        d.observationId = img.observationId() == null ? null : NamedValues.value(img.observationId()).toString();
        return d;
    }

    OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new OrganismImage<>(
                NamedValues.read(VertebrateImageId.class, id),
                VertebrateRankName.read(parentRank, parentName),
                dateAdded,
                NamedValues.read(PhotoId.class, photoId),
                NamedValues.read(VertebrateObservationId.class, observationId));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(VertebrateImageId.class, id) != null, "id")
                .notBlank(parentRank, "parentRank")
                .maxLength(parentRank, 16, "parentRank")
                .enumValue(parentRank, LinealRank.class, "parentRank")
                .isTrue(VertebrateRankName.isVertebrateRank(Enums.named(LinealRank.class, parentRank)), "isVertebrateRank")
                .kebabFormat(parentName, "parentName")
                .maxLength(parentName, 64, "parentName")
                .notNull(dateAdded, "dateAdded")
                .isTrue(NamedValues.read(PhotoId.class, photoId) != null, "photoId")
                .whenNotNull(observationId, o -> o
                        .isTrue(NamedValues.read(VertebrateObservationId.class, observationId) != null, "observationId"));
    }
}
