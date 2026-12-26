package com.naturalist.plants;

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
 * The plant ranks' side of moving a catalogue photo: finds, keeps and removes a photo on a plant page. A
 * sighted photo is kept through {@link PlantSharePhotoTransaction}; a photo is removed through
 * {@link PlantRemoveRankPhotoTransaction}. A subject from another domain is refused, counted ({@code plantDomain}).
 */
@DomainService
class PlantRankPhotoKeeper
        implements RankPhotoKeeper<RemovedPhoto<PlantImageId, PlantObservationId, PlantRankName>> {

    private static final PlantsDomain PLANTS_DOMAIN = new PlantsDomain();

    private static final Observer observer = Observer.forClass(PlantRankPhotoKeeper.class);
    private final PlantCataloguedRanks cataloguedRanks;
    private final PlantQuery.ImageQuery imageQuery;
    private final PlantQuery.ObservationQuery observationQuery;
    private final PlantEntityCommands commands;
    private final PlantSharePhotoTransaction shareTransaction;
    private final PlantRemoveRankPhotoTransaction removeTransaction;

    PlantRankPhotoKeeper(PlantCataloguedRanks cataloguedRanks, PlantQuery.ImageQuery imageQuery,
                         PlantQuery.ObservationQuery observationQuery, PlantEntityCommands commands,
                         PlantSharePhotoTransaction shareTransaction,
                         PlantRemoveRankPhotoTransaction removeTransaction) {
        this.cataloguedRanks = cataloguedRanks;
        this.imageQuery = imageQuery;
        this.observationQuery = observationQuery;
        this.commands = commands;
        this.shareTransaction = shareTransaction;
        this.removeTransaction = removeTransaction;
    }

    @Override
    public DomainId domain() {
        return PLANTS_DOMAIN;
    }

    @Override
    public boolean holds(EntityRef rank) {
        observer.arguments("holds", i -> i
                .valueObject(rank, "rank")
                .whenNotNull(rank, c -> c.isTrue(isPlantRank(rank), "plantDomain")))
                .throwWhenInvalid();
        return cataloguedRanks.holds((PlantRankName) rank.name());
    }

    @Override
    public List<FoundRankPhoto<RemovedPhoto<PlantImageId, PlantObservationId, PlantRankName>>> find(
            Set<EntityRef> subjects, PhotoId photo) {
        MethodObserver methodObserver = observer.forMethod("find");
        methodObserver.arguments(i -> i
                .observableCollection(subjects, "subjects")
                .whenNotNull(subjects, c -> c
                        .isTrue(subjects.stream().allMatch(PlantRankPhotoKeeper::isPlantRank), "plantDomain"))
                .entityId(photo, "photo"))
                .throwWhenInvalid();
        Set<PlantRankName> ranks = subjects.stream()
                .map(subject -> (PlantRankName) subject.name())
                .collect(Collectors.toSet());
        Map<PlantRankName, List<OrganismImage<PlantImageId, PlantObservationId, PlantRankName>>> byRank =
                imageQuery.forParentNames(ranks).stream()
                        .filter(Objects::nonNull)
                        .collect(Collectors.groupingBy(OrganismImage::parentName));

        // The image that stands for the photo on each rank: the first that can be read
        Map<EntityRef, OrganismImage<PlantImageId, PlantObservationId, PlantRankName>> shown = new LinkedHashMap<>();
        for (EntityRef subject : subjects) {
            byRank.getOrDefault((PlantRankName) subject.name(), List.of()).stream()
                    .filter(image -> photo.equals(image.photo()))
                    .filter(methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "image")))
                    .findFirst()
                    .ifPresent(image -> shown.put(subject, image));
        }
        Map<PlantObservationId, OrganismObservation<PlantObservationId, PlantRankName>> observations =
                observationsOf(shown.values());

        List<FoundRankPhoto<RemovedPhoto<PlantImageId, PlantObservationId, PlantRankName>>> found =
                new ArrayList<>();
        for (EntityRef subject : subjects) {
            List<OrganismImage<PlantImageId, PlantObservationId, PlantRankName>> atRank =
                    byRank.getOrDefault((PlantRankName) subject.name(), List.of());
            if (atRank.stream().anyMatch(image -> photo.equals(image.photo()))) {
                @Nullable OrganismImage<PlantImageId, PlantObservationId, PlantRankName> image = shown.get(subject);
                found.add(new FoundRankPhoto<>(subject,
                        image == null ? null : rankPhoto(methodObserver, subject, image, observations),
                        rowsOf(photo, atRank)));
            }
        }
        return found;
    }

    /** The observations the images sit under, in one read. */
    private Map<PlantObservationId, OrganismObservation<PlantObservationId, PlantRankName>> observationsOf(
            Collection<OrganismImage<PlantImageId, PlantObservationId, PlantRankName>> images) {
        Set<PlantObservationId> ids = images.stream()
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
            OrganismImage<PlantImageId, PlantObservationId, PlantRankName> image,
            Map<PlantObservationId, OrganismObservation<PlantObservationId, PlantRankName>> observations) {
        @Nullable PlantObservationId observationId = image.observationId();
        if (observationId == null) {
            return new RankPhoto(subject, image.photo(), image.dateAdded(), null);
        }
        @Nullable OrganismObservation<PlantObservationId, PlantRankName> observation =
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
    private static RemovedPhoto<PlantImageId, PlantObservationId, PlantRankName> rowsOf(
            PhotoId photo, List<OrganismImage<PlantImageId, PlantObservationId, PlantRankName>> atRank) {
        List<OrganismImage<PlantImageId, PlantObservationId, PlantRankName>> ofPhoto = atRank.stream()
                .filter(image -> photo.equals(image.photo()))
                .toList();
        Set<PlantObservationId> stillReferenced = atRank.stream()
                .filter(image -> !ofPhoto.contains(image))
                .map(OrganismImage::observationId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<PlantObservationId> observations = ofPhoto.stream()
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
                .whenNotNull(photo, c -> c.isTrue(isPlantRank(photo.subject()), "plantDomain")))
                .throwWhenInvalid();
        PlantRankName rank = (PlantRankName) photo.subject().name();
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
            OrganismImage<PlantImageId, PlantObservationId, PlantRankName> image = new OrganismImage<>(
                    PlantImageId.create(), rank, photo.dateAdded(), photo.photo(), null);
            methodObserver.state(s -> s
                    .namedEntity(image, "image"))
                    .throwWhenInvalid();
            commands.images().insert(image);
            return;
        }
        PlantObservationId observationId = PlantObservationId.create();
        OrganismObservation<PlantObservationId, PlantRankName> observation = new OrganismObservation<>(
                observationId, sighted.observedBy(), rank, sighted.observedOn(), sighted.notes(),
                sighted.location(), null, null);
        ObservedPhoto<PlantImageId, PlantObservationId, PlantRankName> kept = new ObservedPhoto<>(observation,
                new OrganismImage<>(PlantImageId.create(), rank, photo.dateAdded(), photo.photo(), observationId));
        methodObserver.state(s -> s
                .aggregate(kept, "kept"))
                .throwWhenInvalid();
        shareTransaction.execute(kept);
    }

    @Override
    public void remove(FoundRankPhoto<RemovedPhoto<PlantImageId, PlantObservationId, PlantRankName>> found) {
        MethodObserver methodObserver = observer.forMethod("remove");
        methodObserver.arguments(i -> i
                .readModel(found, "found")
                .whenNotNull(found, c -> c
                        .isTrue(isPlantRank(found.subject()), "plantDomain")
                        .aggregate(found.rows(), "removed")))
                .throwWhenInvalid();
        removeTransaction.execute(found.rows());
    }

    private static boolean isPlantRank(@Nullable EntityRef ref) {
        return ref != null && PLANTS_DOMAIN.equals(ref.domain()) && ref.name() instanceof PlantRankName;
    }
}
