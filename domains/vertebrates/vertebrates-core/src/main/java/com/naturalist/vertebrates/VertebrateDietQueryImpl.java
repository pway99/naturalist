package com.naturalist.vertebrates;

import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.vertebrates.VertebrateEntityCollections.DietCollection;

import java.util.Set;

@DomainService
class VertebrateDietQueryImpl
        extends AbstractEntityQuery<VertebrateDietId, VertebrateDiet, DietCollection, VertebrateRepository.DietRepository>
        implements VertebrateQuery.DietQuery {

    VertebrateDietQueryImpl(VertebrateRepository.DietRepository repository) {
        super(repository);
    }

    @Override
    public DietCollection findByNameSet(Set<VertebrateDietId> names) {
        observer().arguments("findByNameSet", i -> i
                .identifierSet(names, "names"))
                .throwWhenInvalid();
        return DietCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public DietCollection forSubjects(Set<VertebrateRankName> subjects) {
        observer().arguments("forSubjects", i -> i
                .identifierSet(subjects, "subjects"))
                .throwWhenInvalid();
        return DietCollection.of(repository().getBySubjects(subjects));
    }
}
