package com.naturalist.soil;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.zone.ZoneId;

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
    public List<SoilProfileInfo> getByZoneNames(Set<ZoneId> zones) {
        observer().arguments("getByZoneNames", i -> i.identifierSet(zones, "zones"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(profile -> zones.contains(profile.zone()))
                .toList();
    }
}
