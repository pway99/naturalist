package com.naturalist.zone;

import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.zone.ZoneEntityCollections.ZoneInfoCollection;

import java.util.Set;

/**
 * Thin adapter for {@link ZoneQuery.InfoQuery}: observe, dispatch, delegate (ADR-010).
 */
@DomainService
class ZoneInfoQueryImpl
        extends AbstractEntityQuery<ZoneName, ZoneInfo, ZoneInfoCollection, ZoneRepository.InfoRepository>
        implements ZoneQuery.InfoQuery {

    ZoneInfoQueryImpl(ZoneRepository.InfoRepository repository) {
        super(repository);
    }

    @Override
    public ZoneInfoCollection findByNameSet(Set<ZoneName> names) {
        observer().arguments("findByNameSet", i -> i.entityNameCollection(names, "names"))
                .throwWhenInvalid();
        return ZoneInfoCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public ZoneInfoCollection all() {
        return ZoneInfoCollection.of(repository().getAll());
    }
}
