package com.naturalist.identification;

import com.naturalist.ddd.EntityId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.photos.PhotoId;
import com.naturalist.taxonomy.RankName;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Which photos of an organism's page its viewer may move: what the organism domains' rank pages share of asking
 * {@link RankPhotoQuery#movable}. The link it decides is an extra, so a failure costs the page its links and nothing
 * else.
 */
public final class MovableRankPhotos {

    private static final Observer observer = Observer.forClass(MovableRankPhotos.class);

    private final RankPhotoQuery rankPhotoQuery;

    public MovableRankPhotos(RankPhotoQuery rankPhotoQuery) {
        this.rankPhotoQuery = rankPhotoQuery;
    }

    /**
     * The photos of {@code images} the viewer may move. Who added them is read once, and nothing is read for a visitor,
     * who is neither an admin nor a naturalist. An image whose observation cannot be read is left out, since nobody can
     * say who added it. Empty when a read fails.
     *
     * @param naturalist   the viewer as a naturalist, or null
     * @param observations reads the observations with these ids, in one batch
     */
    public <I extends EntityId, O extends EntityId, R extends RankName> Set<PhotoId> among(
            List<OrganismImage<I, O, R>> images, Boolean admin, @Nullable NaturalistName naturalist,
            Function<Set<O>, Stream<OrganismObservation<O, R>>> observations) {
        MethodObserver methodObserver = observer.forMethod("among");
        if (methodObserver.arguments(i -> i
                .notNull(images, "images")
                .notNull(admin, "admin")
                .entityNameOrNull(naturalist, "naturalist")
                .notNull(observations, "observations"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Set.of();
        }
        if (!admin && naturalist == null) {
            return Set.of();
        }
        RankPhotoMover mover = new RankPhotoMover(admin, naturalist);
        if (methodObserver.state(s -> s
                .valueObject(mover, "mover"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Set.of();
        }
        List<OrganismImage<I, O, R>> shown = images.stream()
                .filter(methodObserver.validArguments(Level.WARN, (i, image) -> i.namedEntity(image, "image")))
                .toList();
        Set<O> sightings = shown.stream()
                .map(OrganismImage::observationId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        try {
            Map<O, NaturalistName> observers = sightings.isEmpty() ? Map.of() : observations.apply(sightings)
                    .filter(methodObserver.validState(Level.WARN, (s, sighting) -> s.namedEntity(sighting, "sighting")))
                    .collect(Collectors.toMap(OrganismObservation::id, OrganismObservation::observedBy));
            Map<PhotoId, Optional<NaturalistName>> addedBy = shown.stream()
                    .filter(methodObserver.validState(Level.WARN, (s, image) -> s
                            .isTrue(image.observationId() == null || observers.containsKey(image.observationId()),
                                    "sightingRead")))
                    .collect(Collectors.toMap(OrganismImage::photo,
                            image -> Optional.ofNullable(image.observationId()).map(observers::get),
                            // one photo under two sightings that disagree: nobody can say who added it
                            (one, other) -> one.equals(other) ? one : Optional.empty()));
            return addedBy.isEmpty() ? Set.of() : rankPhotoQuery.movable(mover, addedBy);
        } catch (RuntimeException failed) {
            // the photo store and the catalogue share no narrower type
            methodObserver.noticeError("movablePhotosRead", failed, Handling.SWALLOWED);
            return Set.of();
        }
    }
}
