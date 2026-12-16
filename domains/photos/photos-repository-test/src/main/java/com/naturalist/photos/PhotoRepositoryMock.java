package com.naturalist.photos;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.util.Set;

/**
 * In-memory {@link PhotoRepository} backed by {@link PhotoTestEntitySource}.
 */
@MockDomainService
class PhotoRepositoryMock
        extends AbstractTestEntityRepository<PhotoId, Photo, PhotoTestEntitySource>
        implements PhotoRepository {

    PhotoRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public void delete(PhotoId id) {
        observer().arguments("delete", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        testEntitySource().delete(Set.of(id));
    }

    @Override
    public void deleteAll(Set<PhotoId> ids) {
        observer().arguments("deleteAll", i -> i
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        testEntitySource().delete(Set.copyOf(ids));
    }
}
