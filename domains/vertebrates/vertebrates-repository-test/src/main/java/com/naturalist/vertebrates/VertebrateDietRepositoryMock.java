package com.naturalist.vertebrates;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.util.List;
import java.util.Set;

@MockDomainService
class VertebrateDietRepositoryMock
        extends AbstractTestEntityRepository<VertebrateDietId, VertebrateDiet, VertebrateDietTestEntitySource>
        implements VertebrateRepository.DietRepository {

    VertebrateDietRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<VertebrateDiet> getBySubjects(Set<VertebrateRankName> subjects) {
        observer().arguments("getBySubjects", i -> i
                .identifierSet(subjects, "subjects"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(fact -> subjects.contains(fact.subject()))
                .toList();
    }
}
