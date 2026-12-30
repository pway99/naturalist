package com.naturalist.vertebrates;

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
 * Keeps an approved journal photo on a vertebrate page: checks that the catalogue holds the subject at its rank (one
 * select), then, unless an image of that rank already references the photo, builds the observation and the image under it and hands both to {@link VertebrateSharePhotoTransaction}.
 * The image references the journal's {@link PhotoId}; nothing is copied or stored here. A correction that moves the
 * photo to another rank withdraws it from this one through {@link VertebrateWithdrawPhotoTransaction}.
 */
@DomainService
class VertebratePhotoCommandImpl implements VertebrateCommand.PhotoCommand {

    private static final Observer observer = Observer.forClass(VertebratePhotoCommandImpl.class);
    private final VertebrateCataloguedRanks cataloguedRanks;
    private final VertebrateQuery.ImageQuery imageQuery;
    private final VertebrateQuery.ObservationQuery observationQuery;
    private final VertebrateSharePhotoTransaction transaction;
    private final VertebrateWithdrawPhotoTransaction withdrawTransaction;

    VertebratePhotoCommandImpl(VertebrateCataloguedRanks cataloguedRanks,
                               VertebrateQuery.ImageQuery imageQuery, VertebrateQuery.ObservationQuery observationQuery,
                               VertebrateSharePhotoTransaction transaction,
                               VertebrateWithdrawPhotoTransaction withdrawTransaction) {
        this.cataloguedRanks = cataloguedRanks;
        this.imageQuery = imageQuery;
        this.transaction = transaction;
        this.withdrawTransaction = withdrawTransaction;
        this.observationQuery = observationQuery;
    }

    @Override
    public void share(VertebrateRankName subject, PhotoId photo, NaturalistName naturalist, Instant observedOn) {
        MethodObserver methodObserver = observer.forMethod("share");
        methodObserver.arguments(i -> i
                .identifier(subject, "subject")
                .entityId(photo, "photo")
                .entityName(naturalist, "naturalist")
                .notNull(observedOn, "observedOn"))
                .throwWhenInvalid();
        // A rank the catalogue does not hold has no page to show the photo on: refused, counted, nothing written.
        boolean catalogued = cataloguedRanks.holds(subject);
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

        VertebrateObservationId observationId = VertebrateObservationId.create();
        OrganismObservation<VertebrateObservationId, VertebrateRankName> observation = new OrganismObservation<>(
                observationId, naturalist, subject, observedOn, null, null, null, null);
        OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> image = new OrganismImage<>(
                VertebrateImageId.create(), subject, Instant.now(), photo, observationId);
        ObservedPhoto<VertebrateImageId, VertebrateObservationId, VertebrateRankName> shared = new ObservedPhoto<>(observation, image);
        methodObserver.state(s -> s
                .aggregate(shared, "shared"))
                .throwWhenInvalid();
        transaction.execute(shared);
    }

    @Override
    public void withdraw(VertebrateRankName subject, PhotoId photo, NaturalistName naturalist) {
        MethodObserver methodObserver = observer.forMethod("withdraw");
        methodObserver.arguments(i -> i
                .identifier(subject, "subject")
                .entityId(photo, "photo")
                .entityName(naturalist, "naturalist"))
                .throwWhenInvalid();
        // One read of the rank's images. An image sits at its observation's subject, so every image that could still
        // reference an observation of this rank is among them.
        List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> atRank =
                imageQuery.forParentName(subject).stream().toList();
        // A catalogue image of the photo has no observation, and is never the naturalist's to withdraw.
        Set<VertebrateObservationId> underPhoto = atRank.stream()
                .filter(image -> image != null && photo.equals(image.photo()))
                .map(OrganismImage::observationId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        // One batched read of the observations those images sit under, keeping only the naturalist's own.
        List<OrganismObservation<VertebrateObservationId, VertebrateRankName>> theirs = underPhoto.isEmpty()
                ? List.of()
                : observationQuery.findByNameSet(underPhoto).stream()
                .filter(methodObserver.validState(Level.WARN, (s, observation) -> s.namedEntity(observation, "observation")))
                .filter(observation -> naturalist.equals(observation.observedBy()))
                .toList();
        Set<VertebrateObservationId> theirIds = theirs.stream()
                .map(OrganismObservation::id)
                .collect(Collectors.toSet());
        List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> ofPhoto = atRank.stream()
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
        Set<VertebrateObservationId> stillReferenced = atRank.stream()
                .filter(image -> image != null && !ofPhoto.contains(image))
                .map(OrganismImage::observationId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<VertebrateObservationId> observations = ofPhoto.stream()
                .map(OrganismImage::observationId)
                .filter(observation -> !stillReferenced.contains(observation))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        WithdrawnPhoto<VertebrateImageId, VertebrateObservationId, VertebrateRankName> withdrawn =
                new WithdrawnPhoto<>(subject, photo, naturalist, ofPhoto, theirs, observations);
        methodObserver.state(s -> s
                .aggregate(withdrawn, "withdrawn"))
                .throwWhenInvalid();
        withdrawTransaction.execute(withdrawn);
    }
}
