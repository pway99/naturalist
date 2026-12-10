package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.traits.EolTraitEntityCollections.TraitReleaseCollection;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;

import java.util.Optional;
import java.util.Set;

@DomainService
class EolTraitReleaseQueryImpl
        extends AbstractEntityQuery<EolTraitReleaseName, EolTraitRelease, TraitReleaseCollection,
        EolTraitRepository.ReleaseRepository>
        implements EolTraitQuery.ReleaseQuery {

    EolTraitReleaseQueryImpl(EolTraitRepository.ReleaseRepository repository) {
        super(repository);
    }

    @Override
    public TraitReleaseCollection findByNameSet(Set<EolTraitReleaseName> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return TraitReleaseCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public Optional<EolTraitRelease> current() {
        return repository().getCurrent()
                .filter(observer().validState("current", Level.WARN, (i, found) -> i.namedEntity(found, "release")));
    }
}
