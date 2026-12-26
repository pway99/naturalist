package com.naturalist.identification;

import com.naturalist.catalog.EntityRef;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.photos.Photo;
import com.naturalist.photos.PhotoCollection;
import com.naturalist.photos.PhotoId;
import com.naturalist.photos.PhotoQuery;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Answers which rank photos a person may move, by {@link RankPhotoPermission}. A photo the photo store does not hold,
 * or holds invalid, is not movable.
 */
@DomainService
class RankPhotoQueryImpl implements RankPhotoQuery {

    private static final Observer observer = Observer.forClass(RankPhotoQueryImpl.class);

    private final List<RankPhotoKeeper<?>> keepers;
    private final PhotoQuery photoQuery;

    RankPhotoQueryImpl(List<RankPhotoKeeper<?>> keepers, PhotoQuery photoQuery) {
        this.keepers = List.copyOf(keepers);
        this.photoQuery = photoQuery;
    }

    @Override
    public Optional<RankPhoto> find(RankPhotoMover mover, EntityRef subject, PhotoId photo) {
        MethodObserver methodObserver = observer.forMethod("find");
        methodObserver.arguments(i -> i
                .valueObject(mover, "mover")
                .valueObject(subject, "subject")
                .entityId(photo, "photo"))
                .throwWhenInvalid();

        Optional<RankPhoto> found = KeeperRouting.route(subject.domain(), keepers)
                .flatMap(keeper -> keeper.find(Set.of(subject), photo).stream()
                        .<RankPhoto>map(FoundRankPhoto::photo)
                        .filter(Objects::nonNull)
                        .findFirst());
        if (methodObserver.state(s -> s
                .isPresent(found, "photoOnRank"))
                .observe(Level.INFO)
                .isNotValid()) {
            return Optional.empty();
        }
        Optional<Photo> stored = photoQuery.byId(photo);
        if (methodObserver.state(s -> s
                .readModel(found.orElse(null), "found")
                .namedEntity(stored.orElse(null), "stored"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Optional.empty();
        }
        RankPhoto rankPhoto = found.orElseThrow();
        boolean allowed = RankPhotoPermission.allows(mover, stored.orElseThrow(), rankPhoto.addedBy());
        return methodObserver.state(s -> s
                .isTrue(allowed, "mayMove"))
                .observe(Level.INFO)
                .isNotValid() ? Optional.empty() : found;
    }

    @Override
    public Set<PhotoId> movable(RankPhotoMover mover, Map<PhotoId, Optional<NaturalistName>> addedBy) {
        MethodObserver methodObserver = observer.forMethod("movable");
        methodObserver.arguments(i -> i
                .valueObject(mover, "mover")
                .entries(addedBy, "addedBy",
                        (c, photo) -> c.entityId(photo, "photo"),
                        (c, naturalist) -> c
                                .notNull(naturalist, "naturalist")
                                .whenNotNull(naturalist, n -> n
                                        .entityNameOrNull(naturalist.orElse(null), "naturalist"))))
                .throwWhenInvalid();
        if (addedBy.isEmpty()) {
            return Set.of();
        }

        PhotoCollection stored = photoQuery.byIds(addedBy.keySet());
        methodObserver.state(s -> s
                .isTrue(stored.size() == addedBy.size(), "photosStored"))
                .observe(Level.WARN);
        return stored.stream()
                .filter(methodObserver.validState(Level.WARN, (s, photo) -> s.namedEntity(photo, "photo")))
                .filter(photo -> RankPhotoPermission.allows(mover, photo, addedBy.get(photo.id()).orElse(null)))
                .map(Photo::id)
                .collect(Collectors.toUnmodifiableSet());
    }
}
