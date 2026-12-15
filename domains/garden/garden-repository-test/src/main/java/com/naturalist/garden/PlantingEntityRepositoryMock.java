package com.naturalist.garden;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.plants.PlantRankName;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;

import java.util.List;

/**
 * In-memory {@link PlantingRepository} backed by {@link PlantingTestEntitySource}.
 */
@MockDomainService
class PlantingEntityRepositoryMock
        extends AbstractTestEntityRepository<PlantingId, Planting, PlantingTestEntitySource>
        implements PlantingRepository {

    protected PlantingEntityRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<Planting> getByZoneName(ZoneId zone) {
        observer().arguments("getByZoneName", i -> i.entityId(zone, "zone"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(planting -> zone.equals(planting.zone()))
                .toList();
    }

    @Override
    public List<Planting> getBySubZoneName(SubZoneName subZoneName) {
        observer().arguments("getBySubZoneName", i -> i.entityName(subZoneName, "subZoneName"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(planting -> subZoneName.equals(planting.subZoneName()))
                .toList();
    }

    @Override
    public List<Planting> getByPlantName(PlantRankName plantName) {
        observer().arguments("getByPlantName", i -> i.identifier(plantName, "plantName"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(planting -> plantName.equals(planting.plantName()))
                .toList();
    }
}
