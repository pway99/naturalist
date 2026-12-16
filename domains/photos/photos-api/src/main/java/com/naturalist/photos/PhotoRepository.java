package com.naturalist.photos;

import com.naturalist.data.EntityRepository;

/**
 * Repository for {@link Photo} entities (one entity, so no namespace: the N=1 collapse). Package-private; other domains
 * read through {@link PhotoQuery} and write through {@link PhotoCommand}.
 */
interface PhotoRepository extends EntityRepository<PhotoId, Photo> {

    /** Removes the photo row; an unknown id is a no-op. */
    void delete(PhotoId id);
}
