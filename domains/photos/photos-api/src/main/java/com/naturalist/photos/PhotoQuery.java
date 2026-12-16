package com.naturalist.photos;

import java.util.Optional;
import java.util.Set;

/**
 * Reads stored photos by id. It answers whatever the id names, private or public: a caller that shows a photo to
 * someone filters with {@link Photo#visibleTo}.
 *
 * <pre>{@code
 * photoQuery.byId(id).filter(photo -> photo.visibleTo(viewer));   // one photo, if this viewer may see it
 * photoQuery.byIds(ids);                                          // a page's photos, in one read
 * }</pre>
 */
public interface PhotoQuery {

    /** The photo, or empty when no photo has this id. */
    Optional<Photo> byId(PhotoId id);

    /** The photos with any of these ids, in one read; an unknown id is left out. Input-bounded by the ids. */
    PhotoCollection byIds(Set<PhotoId> ids);
}
