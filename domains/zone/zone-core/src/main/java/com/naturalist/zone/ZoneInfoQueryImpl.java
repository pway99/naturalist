package com.naturalist.zone;

import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.zone.ZoneEntityCollections.ZoneInfoCollection;

import java.util.Set;

/**
 * Thin adapter for {@link ZoneQuery.InfoQuery}: observe, dispatch, delegate (ADR-010).
 */
@DomainService
class ZoneInfoQueryImpl
        extends AbstractEntityQuery<ZoneId, ZoneInfo, ZoneInfoCollection, ZoneRepository.InfoRepository>
        implements ZoneQuery.InfoQuery {

    ZoneInfoQueryImpl(ZoneRepository.InfoRepository repository) {
        super(repository);
    }

    @Override
    public ZoneInfoCollection findByNameSet(Set<ZoneId> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return ZoneInfoCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public ZoneInfoCollection all() {
        return ZoneInfoCollection.of(repository().getAll());
    }

    @Override
    public ZoneInfoCollection visibleTo(NaturalistName naturalist) {
        observer().arguments("visibleTo", i -> i.entityName(naturalist, "naturalist"))
                .throwWhenInvalid();
        return ZoneInfoCollection.of(repository().getVisibleTo(naturalist));
    }
}
