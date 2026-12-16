package com.naturalist.arachnids;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ObservedPhoto;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.observation.WithdrawnPhoto;
import com.naturalist.photos.PhotoId;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Keeps an approved journal photo on an arachnid page: checks that the catalogue holds the subject at its rank (one
 * select), then, unless an image of that rank already references the photo, builds the observation and the image under it and hands both to {@link ArachnidSharePhotoTransaction}.
 * The image references the journal's {@link PhotoId}; nothing is copied or stored here. A correction that moves the
 * photo to another rank withdraws it from this one through {@link ArachnidWithdrawPhotoTransaction}.
 */
@DomainService
class ArachnidPhotoCommandImpl implements ArachnidCommand.PhotoCommand {

    private static final Observer observer = Observer.forClass(ArachnidPhotoCommandImpl.class);
    private final ArachnidQuery.SpeciesQuery speciesQuery;
    private final ArachnidQuery.GenusQuery genusQuery;
    private final ArachnidQuery.FamilyQuery familyQuery;
    private final ArachnidQuery.OrderQuery orderQuery;
    private final ArachnidQuery.ImageQuery imageQuery;
    private final ArachnidQuery.ObservationQuery observationQuery;
    private final ArachnidSharePhotoTransaction transaction;
    private final ArachnidWithdrawPhotoTransaction withdrawTransaction;

    ArachnidPhotoCommandImpl(ArachnidQuery.SpeciesQuery speciesQuery, ArachnidQuery.GenusQuery genusQuery,
                             ArachnidQuery.FamilyQuery familyQuery, ArachnidQuery.OrderQuery orderQuery,
                             ArachnidQuery.ImageQuery imageQuery, ArachnidQuery.ObservationQuery observationQuery,
                             ArachnidSharePhotoTransaction transaction,
                             ArachnidWithdrawPhotoTransaction withdrawTransaction) {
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
        this.withdrawTransaction = Objects.requireNonNull(withdrawTransaction, "withdrawTransaction");
        this.observationQuery = Objects.requireNonNull(observationQuery, "observationQuery");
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

        ArachnidObservationId observationId = ArachnidObservationId.create();
        OrganismObservation<ArachnidObservationId, ArachnidRankName> observation = new OrganismObservation<>(
                observationId, naturalist, subject, observedOn, null, null, null, null);
        OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> image = new OrganismImage<>(
                ArachnidImageId.create(), subject, Instant.now(), photo, observationId);
        ObservedPhoto<ArachnidImageId, ArachnidObservationId, ArachnidRankName> shared = new ObservedPhoto<>(observation, image);
        methodObserver.state(s -> s
                .aggregate(shared, "shared"))
                .throwWhenInvalid();
        transaction.execute(shared);
    }

    @Override
    public void withdraw(ArachnidRankName subject, PhotoId photo, NaturalistName naturalist) {
        MethodObserver methodObserver = observer.forMethod("withdraw");
        methodObserver.arguments(i -> i
                .identifier(subject, "subject")
                .entityId(photo, "photo")
                .entityName(naturalist, "naturalist"))
                .throwWhenInvalid();
        // One read of the rank's images. An image sits at its observation's subject, so every image that could still
        // reference an observation of this rank is among them.
        List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> atRank =
                imageQuery.forParentName(subject).stream().toList();
        // A catalogue image of the photo has no observation, and is never the naturalist's to withdraw.
        Set<ArachnidObservationId> underPhoto = atRank.stream()
                .filter(image -> image != null && photo.equals(image.photo()))
                .map(OrganismImage::observationId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        // One batched read of the observations those images sit under, keeping only the naturalist's own.
        List<OrganismObservation<ArachnidObservationId, ArachnidRankName>> theirs = underPhoto.isEmpty()
                ? List.of()
                : observationQuery.findByNameSet(underPhoto).stream()
                .filter(methodObserver.validState(Level.WARN, (s, observation) -> s.namedEntity(observation, "observation")))
                .filter(observation -> naturalist.equals(observation.observedBy()))
                .toList();
        Set<ArachnidObservationId> theirIds = theirs.stream()
                .map(OrganismObservation::id)
                .collect(Collectors.toSet());
        List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> ofPhoto = atRank.stream()
                .filter(image -> image != null && photo.equals(image.photo()))
                .filter(image -> image.observationId() != null && theirIds.contains(image.observationId()))
                .toList();
        // Idempotent: nothing of the naturalist's photo on this rank (never shared here, or withdrawn already) is an
        // outcome.
        if (methodObserver.state(s -> s
                .isTrue(!ofPhoto.isEmpty(), "photoShared"))
                .observe(Level.INFO)
                .isNotValid()) {
            return;
        }
        Set<ArachnidObservationId> stillReferenced = atRank.stream()
                .filter(image -> image != null && !ofPhoto.contains(image))
                .map(OrganismImage::observationId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<ArachnidObservationId> observations = ofPhoto.stream()
                .map(OrganismImage::observationId)
                .filter(observation -> !stillReferenced.contains(observation))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        WithdrawnPhoto<ArachnidImageId, ArachnidObservationId, ArachnidRankName> withdrawn =
                new WithdrawnPhoto<>(subject, photo, naturalist, ofPhoto, theirs, observations);
        methodObserver.state(s -> s
                .aggregate(withdrawn, "withdrawn"))
                .throwWhenInvalid();
        withdrawTransaction.execute(withdrawn);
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
