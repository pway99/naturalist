package com.naturalist.soil;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.zone.ZoneName;

import java.util.List;
import java.util.Set;

/**
 * In-memory {@link SoilProfileInfoRepository} backed by {@link SoilProfileInfoTestEntitySource}.
 */
@MockDomainService
class SoilProfileInfoEntityRepositoryMock
        extends AbstractTestEntityRepository<SoilProfileName, SoilProfileInfo, SoilProfileInfoTestEntitySource>
        implements SoilProfileInfoRepository {

    protected SoilProfileInfoEntityRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<SoilProfileInfo> getByZoneNames(Set<ZoneName> zoneNames) {
        observer().arguments("getByZoneNames", i -> i.entityNameCollection(zoneNames, "zoneNames"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(profile -> zoneNames.contains(profile.zoneName()))
                .toList();
    }
}
