package com.naturalist.zone;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.zone.subzone.SubZoneName;

import java.util.List;
import java.util.Set;

/**
 * In-memory {@link ZoneRepository.SubZoneRepository} backed by {@link SubZoneTestEntitySource}.
 */
@MockDomainService
class SubZoneRepositoryMock
        extends AbstractTestEntityRepository<SubZoneName, SubZone, SubZoneTestEntitySource>
        implements ZoneRepository.SubZoneRepository {

    SubZoneRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<SubZone> getByZoneNames(Set<ZoneName> zoneNames) {
        observer().arguments("getByZoneNames", i -> i.entityNameCollection(zoneNames, "zoneNames"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(subZone -> zoneNames.contains(subZone.parentZoneName()))
                .toList();
    }
}
