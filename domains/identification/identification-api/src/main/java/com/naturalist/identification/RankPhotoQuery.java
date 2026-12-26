package com.naturalist.identification;

import com.naturalist.catalog.EntityRef;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.photos.PhotoId;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Which rank photos a person may move: the same rule {@link RankPhotoCommand} applies. An admin may move any
 * catalogue photo; a naturalist, the ones whose observation names them.
 */
public interface RankPhotoQuery {

    /** The photo on {@code subject}; empty when it is not there or {@code mover} may not move it. */
    Optional<RankPhoto> find(RankPhotoMover mover, EntityRef subject, PhotoId photo);

    /**
     * Those of the given photos {@code mover} may move, read in one batch. {@code addedBy} holds, for each photo, the
     * naturalist its observation names, or empty when it has no observation.
     */
    Set<PhotoId> movable(RankPhotoMover mover, Map<PhotoId, Optional<NaturalistName>> addedBy);
}
