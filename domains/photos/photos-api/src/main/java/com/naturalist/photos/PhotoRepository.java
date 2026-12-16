package com.naturalist.photos;

import com.naturalist.data.EntityRepository;

import java.util.Set;

/**
 * Repository for {@link Photo} entities (one entity, so no namespace: the N=1 collapse). Package-private; other domains
 * read through {@link PhotoQuery} and write through {@link PhotoCommand}.
 */
interface PhotoRepository extends EntityRepository<PhotoId, Photo> {

    /** Removes the photo row; an unknown id is a no-op. */
    void delete(PhotoId id);

    /** Removes every listed photo row in one statement; an unknown id, or an empty set, is a no-op. */
    void deleteAll(Set<PhotoId> ids);
}
