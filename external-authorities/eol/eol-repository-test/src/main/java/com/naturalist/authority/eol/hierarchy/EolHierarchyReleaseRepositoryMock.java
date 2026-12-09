package com.naturalist.authority.eol.hierarchy;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.util.Comparator;
import java.util.Optional;

@MockDomainService
class EolHierarchyReleaseRepositoryMock
        extends AbstractTestEntityRepository<EolReleaseName, EolHierarchyRelease, EolHierarchyReleaseTestEntitySource>
        implements EolHierarchyRepository.ReleaseRepository {

    EolHierarchyReleaseRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public Optional<EolHierarchyRelease> getCurrent() {
        return testEntitySource().entityStream()
                .max(Comparator.comparing(EolHierarchyRelease::importedAt, Comparator.nullsFirst(Comparator.naturalOrder())));
    }
}
