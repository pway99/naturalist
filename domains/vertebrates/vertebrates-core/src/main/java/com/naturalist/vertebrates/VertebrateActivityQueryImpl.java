package com.naturalist.vertebrates;

import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.vertebrates.VertebrateEntityCollections.ActivityCollection;

import java.util.Set;

@DomainService
class VertebrateActivityQueryImpl
        extends AbstractEntityQuery<VertebrateActivityId, VertebrateActivity, ActivityCollection, VertebrateRepository.ActivityRepository>
        implements VertebrateQuery.ActivityQuery {

    VertebrateActivityQueryImpl(VertebrateRepository.ActivityRepository repository) {
        super(repository);
    }

    @Override
    public ActivityCollection findByNameSet(Set<VertebrateActivityId> names) {
        observer().arguments("findByNameSet", i -> i
                .identifierSet(names, "names"))
                .throwWhenInvalid();
        return ActivityCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public ActivityCollection forSubjects(Set<VertebrateRankName> subjects) {
        observer().arguments("forSubjects", i -> i
                .identifierSet(subjects, "subjects"))
                .throwWhenInvalid();
        return ActivityCollection.of(repository().getBySubjects(subjects));
    }
}
