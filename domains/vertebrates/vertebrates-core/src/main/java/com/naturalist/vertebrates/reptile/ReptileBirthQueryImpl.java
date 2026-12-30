package com.naturalist.vertebrates.reptile;

import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.vertebrates.ReptileBirthId;
import com.naturalist.vertebrates.VertebrateRankName;
import com.naturalist.vertebrates.reptile.ReptileEntityCollections.BirthCollection;

import java.util.Set;

@DomainService
class ReptileBirthQueryImpl
        extends AbstractEntityQuery<ReptileBirthId, ReptileBirth, BirthCollection, ReptileRepository.BirthRepository>
        implements ReptileQuery.BirthQuery {

    ReptileBirthQueryImpl(ReptileRepository.BirthRepository repository) {
        super(repository);
    }

    @Override
    public BirthCollection findByNameSet(Set<ReptileBirthId> names) {
        observer().arguments("findByNameSet", i -> i
                .identifierSet(names, "names"))
                .throwWhenInvalid();
        return BirthCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public BirthCollection forSubjects(Set<VertebrateRankName> subjects) {
        observer().arguments("forSubjects", i -> i
                .identifierSet(subjects, "subjects"))
                .throwWhenInvalid();
        return BirthCollection.of(repository().getBySubjects(subjects));
    }
}
