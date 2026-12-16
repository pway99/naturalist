package com.naturalist.insects;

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
 * Keeps an approved journal photo on an insect page: checks that the catalogue holds the subject at its rank (one
 * select), then, unless an image of that rank already references the photo, builds the observation and the image under it and hands both to {@link InsectSharePhotoTransaction}.
 * The image references the journal's {@link PhotoId}; nothing is copied or stored here. A correction that moves the
 * photo to another rank withdraws it from this one through {@link InsectWithdrawPhotoTransaction}.
 */
@DomainService
class InsectPhotoCommandImpl implements InsectCommand.PhotoCommand {

    private static final Observer observer = Observer.forClass(InsectPhotoCommandImpl.class);
    private final InsectQuery.SpeciesQuery speciesQuery;
    private final InsectQuery.GenusQuery genusQuery;
    private final InsectQuery.FamilyQuery familyQuery;
    private final InsectQuery.OrderQuery orderQuery;
    private final InsectQuery.ImageQuery imageQuery;
    private final InsectQuery.ObservationQuery observationQuery;
    private final InsectSharePhotoTransaction transaction;
    private final InsectWithdrawPhotoTransaction withdrawTransaction;

    InsectPhotoCommandImpl(InsectQuery.SpeciesQuery speciesQuery, InsectQuery.GenusQuery genusQuery,
                           InsectQuery.FamilyQuery familyQuery, InsectQuery.OrderQuery orderQuery,
                           InsectQuery.ImageQuery imageQuery, InsectQuery.ObservationQuery observationQuery,
                           InsectSharePhotoTransaction transaction,
                           InsectWithdrawPhotoTransaction withdrawTransaction) {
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

    @Override
    public void withdraw(InsectRankName subject, PhotoId photo, NaturalistName naturalist) {
        MethodObserver methodObserver = observer.forMethod("withdraw");
        methodObserver.arguments(i -> i
                .identifier(subject, "subject")
                .entityId(photo, "photo")
                .entityName(naturalist, "naturalist"))
                .throwWhenInvalid();
        // One read of the rank's images. An image sits at its observation's subject, so every image that could still
        // reference an observation of this rank is among them.
        List<OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> atRank =
                imageQuery.forParentName(subject).stream().toList();
        // A catalogue image of the photo has no observation, and is never the naturalist's to withdraw.
        Set<InsectObservationId> underPhoto = atRank.stream()
                .filter(image -> image != null && photo.equals(image.photo()))
                .map(OrganismImage::observationId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        // One batched read of the observations those images sit under, keeping only the naturalist's own.
        List<OrganismObservation<InsectObservationId, InsectRankName>> theirs = underPhoto.isEmpty()
                ? List.of()
                : observationQuery.findByNameSet(underPhoto).stream()
                .filter(methodObserver.validState(Level.WARN, (s, observation) -> s.namedEntity(observation, "observation")))
                .filter(observation -> naturalist.equals(observation.observedBy()))
                .toList();
        Set<InsectObservationId> theirIds = theirs.stream()
                .map(OrganismObservation::id)
                .collect(Collectors.toSet());
        List<OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> ofPhoto = atRank.stream()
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
        Set<InsectObservationId> stillReferenced = atRank.stream()
                .filter(image -> image != null && !ofPhoto.contains(image))
                .map(OrganismImage::observationId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<InsectObservationId> observations = ofPhoto.stream()
                .map(OrganismImage::observationId)
                .filter(observation -> !stillReferenced.contains(observation))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        WithdrawnPhoto<InsectImageId, InsectObservationId, InsectRankName> withdrawn =
                new WithdrawnPhoto<>(subject, photo, naturalist, ofPhoto, theirs, observations);
        methodObserver.state(s -> s
                .aggregate(withdrawn, "withdrawn"))
                .throwWhenInvalid();
        withdrawTransaction.execute(withdrawn);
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
