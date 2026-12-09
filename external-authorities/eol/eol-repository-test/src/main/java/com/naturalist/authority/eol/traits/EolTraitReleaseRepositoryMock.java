package com.naturalist.authority.eol.traits;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.util.Comparator;
import java.util.Optional;

@MockDomainService
class EolTraitReleaseRepositoryMock
        extends AbstractTestEntityRepository<EolTraitReleaseName, EolTraitRelease, EolTraitReleaseTestEntitySource>
        implements EolTraitRepository.ReleaseRepository {

    EolTraitReleaseRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public Optional<EolTraitRelease> getCurrent() {
        return testEntitySource().entityStream()
                .max(Comparator.comparing(EolTraitRelease::importedAt, Comparator.nullsFirst(Comparator.naturalOrder())));
    }
}
