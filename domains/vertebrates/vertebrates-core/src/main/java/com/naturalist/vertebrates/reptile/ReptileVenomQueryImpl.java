package com.naturalist.vertebrates.reptile;

import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.vertebrates.ReptileVenomId;
import com.naturalist.vertebrates.VertebrateRankName;
import com.naturalist.vertebrates.reptile.ReptileEntityCollections.VenomCollection;

import java.util.Set;

@DomainService
class ReptileVenomQueryImpl
        extends AbstractEntityQuery<ReptileVenomId, ReptileVenom, VenomCollection, ReptileRepository.VenomRepository>
        implements ReptileQuery.VenomQuery {

    ReptileVenomQueryImpl(ReptileRepository.VenomRepository repository) {
        super(repository);
    }

    @Override
    public VenomCollection findByNameSet(Set<ReptileVenomId> names) {
        observer().arguments("findByNameSet", i -> i
                .identifierSet(names, "names"))
                .throwWhenInvalid();
        return VenomCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public VenomCollection forSubjects(Set<VertebrateRankName> subjects) {
        observer().arguments("forSubjects", i -> i
                .identifierSet(subjects, "subjects"))
                .throwWhenInvalid();
        return VenomCollection.of(repository().getBySubjects(subjects));
    }
}
