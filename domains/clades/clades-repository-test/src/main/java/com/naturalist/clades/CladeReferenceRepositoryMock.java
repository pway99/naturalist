package com.naturalist.clades;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.util.List;
import java.util.Set;

/** In-memory {@link CladeRepository.ReferenceRepository} backed by {@link CladeReferenceTestEntitySource}. */
@MockDomainService
class CladeReferenceRepositoryMock
        extends AbstractTestEntityRepository<CladeReferenceId, CladeReference, CladeReferenceTestEntitySource>
        implements CladeRepository.ReferenceRepository {

    CladeReferenceRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<CladeReference> getByCladeNames(Set<CladeName> clades) {
        observer().arguments("getByCladeNames", i -> i.entityNameCollection(clades, "clades"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(reference -> clades.contains(reference.clade()))
                .toList();
    }

    @Override
    public int delete(Set<CladeReferenceId> ids) {
        observer().arguments("delete", i -> i.identifierSet(ids, "ids"))
                .throwWhenInvalid();
        return testEntitySource().delete(ids);
    }
}
