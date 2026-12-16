package com.naturalist.plants;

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
 * Keeps an approved journal photo on a plant page: checks that the catalogue holds the subject at its rank (one
 * select), then builds the observation and the image under it and hands both to {@link PlantSharePhotoTransaction}.
 * The image references the journal's {@link PhotoId}; nothing is copied or stored here.
 */
@DomainService
class PlantPhotoCommandImpl implements PlantCommand.PhotoCommand {

    private static final Observer observer = Observer.forClass(PlantPhotoCommandImpl.class);
    private final PlantQuery.SpeciesQuery speciesQuery;
    private final PlantQuery.GenusQuery genusQuery;
    private final PlantQuery.FamilyQuery familyQuery;
    private final PlantQuery.OrderQuery orderQuery;
    private final PlantSharePhotoTransaction transaction;

    PlantPhotoCommandImpl(PlantQuery.SpeciesQuery speciesQuery, PlantQuery.GenusQuery genusQuery,
                           PlantQuery.FamilyQuery familyQuery, PlantQuery.OrderQuery orderQuery,
                           PlantSharePhotoTransaction transaction) {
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
    public void share(PlantRankName subject, PhotoId photo, NaturalistName naturalist, Instant observedOn) {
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

        PlantObservationId observationId = PlantObservationId.create();
        OrganismObservation<PlantObservationId, PlantRankName> observation = new OrganismObservation<>(
                observationId, naturalist, subject, observedOn, null, null, null, null);
        OrganismImage<PlantImageId, PlantObservationId, PlantRankName> image = new OrganismImage<>(
                PlantImageId.create(), subject, Instant.now(), photo, observationId);
        transaction.execute(new ObservedPhoto<>(observation, image));
    }

    /** Whether the catalogue holds a record for {@code subject} at its own rank. */
    private boolean catalogued(PlantRankName subject) {
        return switch (subject) {
            case PlantSpeciesName species -> speciesQuery.getByName(species).isPresent();
            case PlantGenusName genus -> genusQuery.getByName(genus).isPresent();
            case PlantFamilyName family -> familyQuery.getByName(family).isPresent();
            case PlantOrderName order -> orderQuery.getByName(order).isPresent();
        };
    }
}
