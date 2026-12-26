package com.naturalist.arachnids;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.identification.FoundRankPhoto;
import com.naturalist.identification.RankPhoto;
import com.naturalist.identification.RankPhotoKeeper;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ObservedPhoto;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.observation.RemovedPhoto;
import com.naturalist.photos.PhotoId;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The arachnid ranks' side of moving a catalogue photo: finds, keeps and removes a photo on an arachnid page. A
 * sighted photo is kept through {@link ArachnidSharePhotoTransaction}; a photo is removed through
 * {@link ArachnidRemoveRankPhotoTransaction}. A subject from another domain is refused, counted
 * ({@code arachnidDomain}).
 */
@DomainService
class ArachnidRankPhotoKeeper
        implements RankPhotoKeeper<RemovedPhoto<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> {

    private static final ArachnidsDomain ARACHNIDS_DOMAIN = new ArachnidsDomain();

    private static final Observer observer = Observer.forClass(ArachnidRankPhotoKeeper.class);
    private final ArachnidCataloguedRanks cataloguedRanks;
    private final ArachnidQuery.ImageQuery imageQuery;
    private final ArachnidQuery.ObservationQuery observationQuery;
    private final ArachnidEntityCommands commands;
    private final ArachnidSharePhotoTransaction shareTransaction;
    private final ArachnidRemoveRankPhotoTransaction removeTransaction;

    ArachnidRankPhotoKeeper(ArachnidCataloguedRanks cataloguedRanks, ArachnidQuery.ImageQuery imageQuery,
                            ArachnidQuery.ObservationQuery observationQuery, ArachnidEntityCommands commands,
                            ArachnidSharePhotoTransaction shareTransaction,
                            ArachnidRemoveRankPhotoTransaction removeTransaction) {
        this.cataloguedRanks = cataloguedRanks;
        this.imageQuery = imageQuery;
        this.observationQuery = observationQuery;
        this.commands = commands;
        this.shareTransaction = shareTransaction;
        this.removeTransaction = removeTransaction;
    }

    @Override
    public DomainId domain() {
        return ARACHNIDS_DOMAIN;
    }

    @Override
    public boolean holds(EntityRef rank) {
        observer.arguments("holds", i -> i
                .valueObject(rank, "rank")
                .whenNotNull(rank, c -> c.isTrue(isArachnidRank(rank), "arachnidDomain")))
                .throwWhenInvalid();
        return cataloguedRanks.holds((ArachnidRankName) rank.name());
    }

    @Override
    public List<FoundRankPhoto<RemovedPhoto<ArachnidImageId, ArachnidObservationId, ArachnidRankName>>> find(
            Set<EntityRef> subjects, PhotoId photo) {
        MethodObserver methodObserver = observer.forMethod("find");
        methodObserver.arguments(i -> i
                .observableCollection(subjects, "subjects")
                .whenNotNull(subjects, c -> c
                        .isTrue(subjects.stream().allMatch(ArachnidRankPhotoKeeper::isArachnidRank), "arachnidDomain"))
                .entityId(photo, "photo"))
                .throwWhenInvalid();
        Set<ArachnidRankName> ranks = subjects.stream()
                .map(subject -> (ArachnidRankName) subject.name())
                .collect(Collectors.toSet());
        Map<ArachnidRankName, List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>>> byRank =
                imageQuery.forParentNames(ranks).stream()
                        .filter(Objects::nonNull)
                        .collect(Collectors.groupingBy(OrganismImage::parentName));

        // The image that stands for the photo on each rank: the first that can be read
        Map<EntityRef, OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> shown = new LinkedHashMap<>();
        for (EntityRef subject : subjects) {
            byRank.getOrDefault((ArachnidRankName) subject.name(), List.of()).stream()
                    .filter(image -> photo.equals(image.photo()))
                    .filter(methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "image")))
                    .findFirst()
                    .ifPresent(image -> shown.put(subject, image));
        }
        Map<ArachnidObservationId, OrganismObservation<ArachnidObservationId, ArachnidRankName>> observations =
                observationsOf(shown.values());

        List<FoundRankPhoto<RemovedPhoto<ArachnidImageId, ArachnidObservationId, ArachnidRankName>>> found =
                new ArrayList<>();
        for (EntityRef subject : subjects) {
            List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> atRank =
                    byRank.getOrDefault((ArachnidRankName) subject.name(), List.of());
            if (atRank.stream().anyMatch(image -> photo.equals(image.photo()))) {
                @Nullable OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> image = shown.get(subject);
                found.add(new FoundRankPhoto<>(subject,
                        image == null ? null : rankPhoto(methodObserver, subject, image, observations),
                        rowsOf(photo, atRank)));
            }
        }
        return found;
    }

    /** The observations the images sit under, in one read. */
    private Map<ArachnidObservationId, OrganismObservation<ArachnidObservationId, ArachnidRankName>> observationsOf(
            Collection<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> images) {
        Set<ArachnidObservationId> ids = images.stream()
                .map(OrganismImage::observationId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return ids.isEmpty() ? Map.of() : observationQuery.findByNameSet(ids).stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(OrganismObservation::id, Function.identity()));
    }

    /** The photo as its image and observation say; null when its sighting cannot be read, for who added it would be lost. */
    private static @Nullable RankPhoto rankPhoto(
            MethodObserver methodObserver, EntityRef subject,
            OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> image,
            Map<ArachnidObservationId, OrganismObservation<ArachnidObservationId, ArachnidRankName>> observations) {
        @Nullable ArachnidObservationId observationId = image.observationId();
        if (observationId == null) {
            return new RankPhoto(subject, image.photo(), image.dateAdded(), null);
        }
        @Nullable OrganismObservation<ArachnidObservationId, ArachnidRankName> observation =
                observations.get(observationId);
        if (methodObserver.state(s -> s
                .isTrue(observation != null, "observationFound"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        if (methodObserver.state(s -> s
                .namedEntity(observation, "observation"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return new RankPhoto(subject, image.photo(), image.dateAdded(), new RankPhoto.Sighted(
                observation.observedBy(), observation.observedOn(), observation.location(), observation.notes()));
    }

    /** What to remove to take the photo off its rank: its images, and the observations no other photo there is under. */
    private static RemovedPhoto<ArachnidImageId, ArachnidObservationId, ArachnidRankName> rowsOf(
            PhotoId photo, List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> atRank) {
        List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> ofPhoto = atRank.stream()
                .filter(image -> photo.equals(image.photo()))
                .toList();
        Set<ArachnidObservationId> stillReferenced = atRank.stream()
                .filter(image -> !ofPhoto.contains(image))
                .map(OrganismImage::observationId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<ArachnidObservationId> observations = ofPhoto.stream()
                .map(OrganismImage::observationId)
                .filter(Objects::nonNull)
                .filter(observation -> !stillReferenced.contains(observation))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return new RemovedPhoto<>(ofPhoto, observations);
    }

    @Override
    public void keep(RankPhoto photo) {
        MethodObserver methodObserver = observer.forMethod("keep");
        methodObserver.arguments(i -> i
                .readModel(photo, "photo")
                .whenNotNull(photo, c -> c.isTrue(isArachnidRank(photo.subject()), "arachnidDomain")))
                .throwWhenInvalid();
        ArachnidRankName rank = (ArachnidRankName) photo.subject().name();
        // Idempotent on the photo: a retried move, or the same move sent twice, finds the image kept and writes nothing.
        boolean notYetOnRank = imageQuery.forParentName(rank).stream()
                .noneMatch(existing -> existing != null && photo.photo().equals(existing.photo()));
        if (methodObserver.state(s -> s
                .isTrue(notYetOnRank, "photoNotYetOnRank"))
                .observe(Level.INFO)
                .isNotValid()) {
            return;
        }

        RankPhoto.@Nullable Sighted sighted = photo.sighted();
        if (sighted == null) {
            OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> image = new OrganismImage<>(
                    ArachnidImageId.create(), rank, photo.dateAdded(), photo.photo(), null);
            methodObserver.state(s -> s
                    .namedEntity(image, "image"))
                    .throwWhenInvalid();
            commands.images().insert(image);
            return;
        }
        ArachnidObservationId observationId = ArachnidObservationId.create();
        OrganismObservation<ArachnidObservationId, ArachnidRankName> observation = new OrganismObservation<>(
                observationId, sighted.observedBy(), rank, sighted.observedOn(), sighted.notes(),
                sighted.location(), null, null);
        ObservedPhoto<ArachnidImageId, ArachnidObservationId, ArachnidRankName> kept = new ObservedPhoto<>(observation,
                new OrganismImage<>(ArachnidImageId.create(), rank, photo.dateAdded(), photo.photo(), observationId));
        methodObserver.state(s -> s
                .aggregate(kept, "kept"))
                .throwWhenInvalid();
        shareTransaction.execute(kept);
    }

    @Override
    public void remove(FoundRankPhoto<RemovedPhoto<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> found) {
        MethodObserver methodObserver = observer.forMethod("remove");
        methodObserver.arguments(i -> i
                .readModel(found, "found")
                .whenNotNull(found, c -> c
                        .isTrue(isArachnidRank(found.subject()), "arachnidDomain")
                        .aggregate(found.rows(), "removed")))
                .throwWhenInvalid();
        removeTransaction.execute(found.rows());
    }

    private static boolean isArachnidRank(@Nullable EntityRef ref) {
        return ref != null && ARACHNIDS_DOMAIN.equals(ref.domain()) && ref.name() instanceof ArachnidRankName;
    }
}
