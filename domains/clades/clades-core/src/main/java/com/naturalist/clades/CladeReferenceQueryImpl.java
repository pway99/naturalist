package com.naturalist.clades;

import com.naturalist.clades.CladeEntityCollections.ReferenceCollection;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;

import java.util.Set;

@DomainService
class CladeReferenceQueryImpl
        extends AbstractEntityQuery<CladeReferenceId, CladeReference, ReferenceCollection,
        CladeRepository.ReferenceRepository>
        implements CladeQuery.ReferenceQuery {

    CladeReferenceQueryImpl(CladeRepository.ReferenceRepository repository) {
        super(repository);
    }

    @Override
    public ReferenceCollection findByNameSet(Set<CladeReferenceId> ids) {
        observer().arguments("findByNameSet", i -> i.identifierSet(ids, "ids"))
                .throwWhenInvalid();
        return ReferenceCollection.of(repository().getByEntityNameSet(ids));
    }

    @Override
    public ReferenceCollection forCladeNames(Set<CladeName> clades) {
        observer().arguments("forCladeNames", i -> i.entityNameCollection(clades, "clades"))
                .throwWhenInvalid();
        if (clades.isEmpty()) {
            return ReferenceCollection.empty();
        }
        return ReferenceCollection.of(repository().getByCladeNames(clades));
    }
}
