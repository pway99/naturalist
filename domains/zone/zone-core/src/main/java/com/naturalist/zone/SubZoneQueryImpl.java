package com.naturalist.zone;

import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.zone.ZoneEntityCollections.SubZoneCollection;
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.zone.subzone.SubZoneName;

import java.util.Set;

/**
 * Thin adapter for {@link ZoneQuery.SubZoneQuery}: observe, dispatch, delegate (ADR-010).
 */
@DomainService
class SubZoneQueryImpl
        extends AbstractEntityQuery<SubZoneName, SubZone, SubZoneCollection, ZoneRepository.SubZoneRepository>
        implements ZoneQuery.SubZoneQuery {

    SubZoneQueryImpl(ZoneRepository.SubZoneRepository repository) {
        super(repository);
    }

    @Override
    public SubZoneCollection findByNameSet(Set<SubZoneName> names) {
        observer().arguments("findByNameSet", i -> i.entityNameCollection(names, "names"))
                .throwWhenInvalid();
        return SubZoneCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public SubZoneCollection forZones(Set<ZoneName> zones) {
        observer().arguments("forZones", i -> i.entityNameCollection(zones, "zones"))
                .throwWhenInvalid();
        return SubZoneCollection.of(repository().getByZoneNames(zones));
    }
}
