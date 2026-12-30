package com.naturalist.vertebrates;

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
 * The vertebrate ranks' side of moving a catalogue photo: finds, keeps and removes a photo on a vertebrate page. A
 * sighted photo is kept through {@link VertebrateSharePhotoTransaction}; a photo is removed through
 * {@link VertebrateRemoveRankPhotoTransaction}. A subject from another domain is refused, counted
 * ({@code vertebrateDomain}).
 */
@DomainService
class VertebrateRankPhotoKeeper
        implements RankPhotoKeeper<RemovedPhoto<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> {

    private static final VertebratesDomain VERTEBRATES_DOMAIN = new VertebratesDomain();

    private static final Observer observer = Observer.forClass(VertebrateRankPhotoKeeper.class);
    private final VertebrateCataloguedRanks cataloguedRanks;
    private final VertebrateQuery.ImageQuery imageQuery;
    private final VertebrateQuery.ObservationQuery observationQuery;
    private final VertebrateEntityCommands commands;
    private final VertebrateSharePhotoTransaction shareTransaction;
    private final VertebrateRemoveRankPhotoTransaction removeTransaction;

    VertebrateRankPhotoKeeper(VertebrateCataloguedRanks cataloguedRanks, VertebrateQuery.ImageQuery imageQuery,
                              VertebrateQuery.ObservationQuery observationQuery, VertebrateEntityCommands commands,
                              VertebrateSharePhotoTransaction shareTransaction,
                              VertebrateRemoveRankPhotoTransaction removeTransaction) {
        this.cataloguedRanks = cataloguedRanks;
        this.imageQuery = imageQuery;
        this.observationQuery = observationQuery;
        this.commands = commands;
        this.shareTransaction = shareTransaction;
        this.removeTransaction = removeTransaction;
    }

    @Override
    public DomainId domain() {
        return VERTEBRATES_DOMAIN;
    }

    @Override
    public boolean holds(EntityRef rank) {
        observer.arguments("holds", i -> i
                .valueObject(rank, "rank")
                .whenNotNull(rank, c -> c.isTrue(isVertebrateRank(rank), "vertebrateDomain")))
                .throwWhenInvalid();
        return cataloguedRanks.holds((VertebrateRankName) rank.name());
    }

    @Override
    public List<FoundRankPhoto<RemovedPhoto<VertebrateImageId, VertebrateObservationId, VertebrateRankName>>> find(
            Set<EntityRef> subjects, PhotoId photo) {
        MethodObserver methodObserver = observer.forMethod("find");
        methodObserver.arguments(i -> i
                .observableCollection(subjects, "subjects")
                .whenNotNull(subjects, c -> c
                        .isTrue(subjects.stream().allMatch(VertebrateRankPhotoKeeper::isVertebrateRank), "vertebrateDomain"))
                .entityId(photo, "photo"))
                .throwWhenInvalid();
        Set<VertebrateRankName> ranks = subjects.stream()
                .map(subject -> (VertebrateRankName) subject.name())
                .collect(Collectors.toSet());
        Map<VertebrateRankName, List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>>> byRank =
                imageQuery.forParentNames(ranks).stream()
                        .filter(Objects::nonNull)
                        .collect(Collectors.groupingBy(OrganismImage::parentName));

        // The image that stands for the photo on each rank: the first that can be read
        Map<EntityRef, OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> shown = new LinkedHashMap<>();
        for (EntityRef subject : subjects) {
            byRank.getOrDefault((VertebrateRankName) subject.name(), List.of()).stream()
                    .filter(image -> photo.equals(image.photo()))
                    .filter(methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "image")))
                    .findFirst()
                    .ifPresent(image -> shown.put(subject, image));
        }
        Map<VertebrateObservationId, OrganismObservation<VertebrateObservationId, VertebrateRankName>> observations =
                observationsOf(shown.values());

        List<FoundRankPhoto<RemovedPhoto<VertebrateImageId, VertebrateObservationId, VertebrateRankName>>> found =
                new ArrayList<>();
        for (EntityRef subject : subjects) {
            List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> atRank =
                    byRank.getOrDefault((VertebrateRankName) subject.name(), List.of());
            if (atRank.stream().anyMatch(image -> photo.equals(image.photo()))) {
                @Nullable OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> image = shown.get(subject);
                found.add(new FoundRankPhoto<>(subject,
                        image == null ? null : rankPhoto(methodObserver, subject, image, observations),
                        rowsOf(photo, atRank)));
            }
        }
        return found;
    }

    /** The observations the images sit under, in one read. */
    private Map<VertebrateObservationId, OrganismObservation<VertebrateObservationId, VertebrateRankName>> observationsOf(
            Collection<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> images) {
        Set<VertebrateObservationId> ids = images.stream()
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
            OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> image,
            Map<VertebrateObservationId, OrganismObservation<VertebrateObservationId, VertebrateRankName>> observations) {
        @Nullable VertebrateObservationId observationId = image.observationId();
        if (observationId == null) {
            return new RankPhoto(subject, image.photo(), image.dateAdded(), null);
        }
        @Nullable OrganismObservation<VertebrateObservationId, VertebrateRankName> observation =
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
    private static RemovedPhoto<VertebrateImageId, VertebrateObservationId, VertebrateRankName> rowsOf(
            PhotoId photo, List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> atRank) {
        List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> ofPhoto = atRank.stream()
                .filter(image -> photo.equals(image.photo()))
                .toList();
        Set<VertebrateObservationId> stillReferenced = atRank.stream()
                .filter(image -> !ofPhoto.contains(image))
                .map(OrganismImage::observationId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<VertebrateObservationId> observations = ofPhoto.stream()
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
                .whenNotNull(photo, c -> c.isTrue(isVertebrateRank(photo.subject()), "vertebrateDomain")))
                .throwWhenInvalid();
        VertebrateRankName rank = (VertebrateRankName) photo.subject().name();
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
            OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> image = new OrganismImage<>(
                    VertebrateImageId.create(), rank, photo.dateAdded(), photo.photo(), null);
            methodObserver.state(s -> s
                    .namedEntity(image, "image"))
                    .throwWhenInvalid();
            commands.images().insert(image);
            return;
        }
        VertebrateObservationId observationId = VertebrateObservationId.create();
        OrganismObservation<VertebrateObservationId, VertebrateRankName> observation = new OrganismObservation<>(
                observationId, sighted.observedBy(), rank, sighted.observedOn(), sighted.notes(),
                sighted.location(), null, null);
        ObservedPhoto<VertebrateImageId, VertebrateObservationId, VertebrateRankName> kept = new ObservedPhoto<>(observation,
                new OrganismImage<>(VertebrateImageId.create(), rank, photo.dateAdded(), photo.photo(), observationId));
        methodObserver.state(s -> s
                .aggregate(kept, "kept"))
                .throwWhenInvalid();
        shareTransaction.execute(kept);
    }

    @Override
    public void remove(FoundRankPhoto<RemovedPhoto<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> found) {
        observer.arguments("remove", i -> i
                .readModel(found, "found")
                .whenNotNull(found, c -> c
                        .isTrue(isVertebrateRank(found.subject()), "vertebrateDomain")
                        .aggregate(found.rows(), "removed")))
                .throwWhenInvalid();
        removeTransaction.execute(found.rows());
    }

    private static boolean isVertebrateRank(@Nullable EntityRef ref) {
        return ref != null && VERTEBRATES_DOMAIN.equals(ref.domain()) && ref.name() instanceof VertebrateRankName;
    }
}
