package com.naturalist.insects;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ObservedPhoto;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.photos.PhotoId;

import java.time.Instant;
import java.util.Objects;

/**
 * Keeps an approved journal photo on an insect page: checks that the catalogue holds the subject at its rank (one
 * select), then, unless an image of that rank already references the photo, builds the observation and the image under it and hands both to {@link InsectSharePhotoTransaction}.
 * The image references the journal's {@link PhotoId}; nothing is copied or stored here.
 */
@DomainService
class InsectPhotoCommandImpl implements InsectCommand.PhotoCommand {

    private static final Observer observer = Observer.forClass(InsectPhotoCommandImpl.class);
    private final InsectQuery.SpeciesQuery speciesQuery;
    private final InsectQuery.GenusQuery genusQuery;
    private final InsectQuery.FamilyQuery familyQuery;
    private final InsectQuery.OrderQuery orderQuery;
    private final InsectQuery.ImageQuery imageQuery;
    private final InsectSharePhotoTransaction transaction;

    InsectPhotoCommandImpl(InsectQuery.SpeciesQuery speciesQuery, InsectQuery.GenusQuery genusQuery,
                           InsectQuery.FamilyQuery familyQuery, InsectQuery.OrderQuery orderQuery,
                           InsectQuery.ImageQuery imageQuery,
                           InsectSharePhotoTransaction transaction) {
        Objects.requireNonNull(speciesQuery, "speciesQuery");
        Objects.requireNonNull(genusQuery, "genusQuery");
        Objects.requireNonNull(familyQuery, "familyQuery");
        Objects.requireNonNull(orderQuery, "orderQuery");
        Objects.requireNonNull(imageQuery, "imageQuery");
        Objects.requireNonNull(transaction, "transaction");
        this.speciesQuery = speciesQuery;
        this.genusQuery = genusQuery;
        this.familyQuery = familyQuery;
        this.orderQuery = orderQuery;
        this.imageQuery = imageQuery;
        this.transaction = transaction;
    }

    @Override
    public void share(InsectRankName subject, PhotoId photo, NaturalistName naturalist, Instant observedOn) {
        MethodObserver methodObserver = observer.forMethod("share");
        methodObserver.arguments(i -> i
                .identifier(subject, "subject")
                .entityId(photo, "photo")
                .entityName(naturalist, "naturalist")
                .notNull(observedOn, "observedOn"))
                .throwWhenInvalid();
        // A rank the catalogue does not hold has no page to show the photo on: refused, counted, nothing written.
        boolean catalogued = catalogued(subject);
        methodObserver.state(s -> s
                .isTrue(catalogued, "subjectCatalogued"))
                .throwWhenInvalid();

        // Idempotent on the photo: one read of the subject's images, filtered in memory, before the transaction. A
        // retried approval finds its earlier image and returns without a second observation.
        boolean notYetShared = imageQuery.forParentName(subject).stream()
                .noneMatch(existing -> photo.equals(existing.photo()));
        if (methodObserver.state(s -> s
                .isTrue(notYetShared, "photoNotYetShared"))
                .observe(Level.INFO)
                .isNotValid()) {
            return;
        }

        InsectObservationId observationId = InsectObservationId.create();
        OrganismObservation<InsectObservationId, InsectRankName> observation = new OrganismObservation<>(
                observationId, naturalist, subject, observedOn, null, null, null, null);
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image = new OrganismImage<>(
                InsectImageId.create(), subject, Instant.now(), photo, observationId);
        ObservedPhoto<InsectImageId, InsectObservationId, InsectRankName> shared = new ObservedPhoto<>(observation, image);
        methodObserver.state(s -> s
                .aggregate(shared, "shared"))
                .throwWhenInvalid();
        transaction.execute(shared);
    }

    /** Whether the catalogue holds a record for {@code subject} at its own rank; a subspecies never has one. */
    private boolean catalogued(InsectRankName subject) {
        return switch (subject) {
            case InsectSpeciesName species -> speciesQuery.getByName(species).isPresent();
            case InsectGenusName genus -> genusQuery.getByName(genus).isPresent();
            case InsectFamilyName family -> familyQuery.getByName(family).isPresent();
            case InsectOrderName order -> orderQuery.getByName(order).isPresent();
            case InsectSubspeciesName subspecies -> false;
        };
    }
}
