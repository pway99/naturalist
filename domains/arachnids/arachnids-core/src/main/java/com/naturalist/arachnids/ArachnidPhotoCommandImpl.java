package com.naturalist.arachnids;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ObservedPhoto;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.photos.PhotoId;

import java.time.Instant;
import java.util.Objects;

/**
 * Keeps an approved journal photo on an arachnid page: checks that the catalogue holds the subject at its rank (one
 * select), then builds the observation and the image under it and hands both to {@link ArachnidSharePhotoTransaction}.
 * The image references the journal's {@link PhotoId}; nothing is copied or stored here.
 */
@DomainService
class ArachnidPhotoCommandImpl implements ArachnidCommand.PhotoCommand {

    private static final Observer observer = Observer.forClass(ArachnidPhotoCommandImpl.class);
    private final ArachnidQuery.SpeciesQuery speciesQuery;
    private final ArachnidQuery.GenusQuery genusQuery;
    private final ArachnidQuery.FamilyQuery familyQuery;
    private final ArachnidQuery.OrderQuery orderQuery;
    private final ArachnidSharePhotoTransaction transaction;

    ArachnidPhotoCommandImpl(ArachnidQuery.SpeciesQuery speciesQuery, ArachnidQuery.GenusQuery genusQuery,
                           ArachnidQuery.FamilyQuery familyQuery, ArachnidQuery.OrderQuery orderQuery,
                           ArachnidSharePhotoTransaction transaction) {
        Objects.requireNonNull(speciesQuery, "speciesQuery");
        Objects.requireNonNull(genusQuery, "genusQuery");
        Objects.requireNonNull(familyQuery, "familyQuery");
        Objects.requireNonNull(orderQuery, "orderQuery");
        Objects.requireNonNull(transaction, "transaction");
        this.speciesQuery = speciesQuery;
        this.genusQuery = genusQuery;
        this.familyQuery = familyQuery;
        this.orderQuery = orderQuery;
        this.transaction = transaction;
    }

    @Override
    public void share(ArachnidRankName subject, PhotoId photo, NaturalistName naturalist, Instant observedOn) {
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

        ArachnidObservationId observationId = ArachnidObservationId.create();
        OrganismObservation<ArachnidObservationId, ArachnidRankName> observation = new OrganismObservation<>(
                observationId, naturalist, subject, observedOn, null, null, null, null);
        OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> image = new OrganismImage<>(
                ArachnidImageId.create(), subject, Instant.now(), photo, observationId);
        transaction.execute(new ObservedPhoto<>(observation, image));
    }

    /** Whether the catalogue holds a record for {@code subject} at its own rank. */
    private boolean catalogued(ArachnidRankName subject) {
        return switch (subject) {
            case ArachnidSpeciesName species -> speciesQuery.getByName(species).isPresent();
            case ArachnidGenusName genus -> genusQuery.getByName(genus).isPresent();
            case ArachnidFamilyName family -> familyQuery.getByName(family).isPresent();
            case ArachnidOrderName order -> orderQuery.getByName(order).isPresent();
        };
    }
}
