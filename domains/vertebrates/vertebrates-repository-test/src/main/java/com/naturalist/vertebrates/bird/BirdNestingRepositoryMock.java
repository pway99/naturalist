package com.naturalist.vertebrates.bird;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.vertebrates.BirdNestingId;
import com.naturalist.vertebrates.VertebrateRankName;

import java.util.List;
import java.util.Set;

@MockDomainService
class BirdNestingRepositoryMock
        extends AbstractTestEntityRepository<BirdNestingId, BirdNesting, BirdNestingTestEntitySource>
        implements BirdNestingRepository {

    BirdNestingRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<BirdNesting> getBySubjects(Set<VertebrateRankName> subjects) {
        observer().arguments("getBySubjects", i -> i
                .identifierSet(subjects, "subjects"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(fact -> subjects.contains(fact.subject()))
                .toList();
    }
}
