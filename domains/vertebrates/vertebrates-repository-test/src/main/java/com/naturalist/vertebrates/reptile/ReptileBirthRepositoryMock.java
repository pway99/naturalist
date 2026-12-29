package com.naturalist.vertebrates.reptile;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.vertebrates.ReptileBirthId;
import com.naturalist.vertebrates.VertebrateRankName;

import java.util.List;
import java.util.Set;

@MockDomainService
class ReptileBirthRepositoryMock
        extends AbstractTestEntityRepository<ReptileBirthId, ReptileBirth, ReptileBirthTestEntitySource>
        implements ReptileRepository.BirthRepository {

    ReptileBirthRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<ReptileBirth> getBySubjects(Set<VertebrateRankName> subjects) {
        observer().arguments("getBySubjects", i -> i
                .identifierSet(subjects, "subjects"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(fact -> subjects.contains(fact.subject()))
                .toList();
    }
}
