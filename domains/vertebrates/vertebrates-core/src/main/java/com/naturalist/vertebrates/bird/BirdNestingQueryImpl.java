package com.naturalist.vertebrates.bird;

import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.vertebrates.BirdNestingId;
import com.naturalist.vertebrates.VertebrateRankName;

import java.util.Set;

@DomainService
class BirdNestingQueryImpl
        extends AbstractEntityQuery<BirdNestingId, BirdNesting, BirdNestingCollection, BirdNestingRepository>
        implements BirdNestingQuery {

    BirdNestingQueryImpl(BirdNestingRepository repository) {
        super(repository);
    }

    @Override
    public BirdNestingCollection findByNameSet(Set<BirdNestingId> names) {
        observer().arguments("findByNameSet", i -> i
                .identifierSet(names, "names"))
                .throwWhenInvalid();
        return BirdNestingCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public BirdNestingCollection forSubjects(Set<VertebrateRankName> subjects) {
        observer().arguments("forSubjects", i -> i
                .identifierSet(subjects, "subjects"))
                .throwWhenInvalid();
        return BirdNestingCollection.of(repository().getBySubjects(subjects));
    }
}
