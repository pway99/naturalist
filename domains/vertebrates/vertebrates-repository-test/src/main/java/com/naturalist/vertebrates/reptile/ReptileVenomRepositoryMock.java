package com.naturalist.vertebrates.reptile;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.vertebrates.ReptileVenomId;
import com.naturalist.vertebrates.VertebrateRankName;

import java.util.List;
import java.util.Set;

@MockDomainService
class ReptileVenomRepositoryMock
        extends AbstractTestEntityRepository<ReptileVenomId, ReptileVenom, ReptileVenomTestEntitySource>
        implements ReptileRepository.VenomRepository {

    ReptileVenomRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<ReptileVenom> getBySubjects(Set<VertebrateRankName> subjects) {
        observer().arguments("getBySubjects", i -> i
                .identifierSet(subjects, "subjects"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(fact -> subjects.contains(fact.subject()))
                .toList();
    }
}
