package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.hierarchy.EolHierarchyEntityCollections.ReleaseCollection;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;

import java.util.Optional;
import java.util.Set;

@DomainService
class EolReleaseQueryImpl
        extends AbstractEntityQuery<
        EolReleaseName,
        EolHierarchyRelease,
        ReleaseCollection,
        EolHierarchyRepository.ReleaseRepository>
        implements EolHierarchyQuery.ReleaseQuery {

    EolReleaseQueryImpl(EolHierarchyRepository.ReleaseRepository repository) {
        super(repository);
    }

    @Override
    public ReleaseCollection findByNameSet(Set<EolReleaseName> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return ReleaseCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public Optional<EolHierarchyRelease> current() {
        return repository().getCurrent()
                .filter(observer().validState("current", Level.WARN, (i, found) -> i.namedEntity(found, "release")));
    }
}
