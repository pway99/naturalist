package com.naturalist.photos;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Observer;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Thin adapter for {@link PhotoQuery}: observe, dispatch, delegate (ADR-010).
 */
@DomainService
class PhotoQueryImpl implements PhotoQuery {

    private static final Observer observer = Observer.forClass(PhotoQueryImpl.class);
    private final PhotoRepository photos;

    PhotoQueryImpl(PhotoRepository photos) {
        this.photos = Objects.requireNonNull(photos, "photos");
    }

    @Override
    public Optional<Photo> byId(PhotoId id) {
        observer.arguments("byId", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        return photos.getByName(id);
    }

    @Override
    public PhotoCollection byIds(Set<PhotoId> ids) {
        observer.arguments("byIds", i -> i
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        return ids.isEmpty() ? PhotoCollection.empty() : PhotoCollection.of(photos.getByEntityNameSet(ids));
    }
}
