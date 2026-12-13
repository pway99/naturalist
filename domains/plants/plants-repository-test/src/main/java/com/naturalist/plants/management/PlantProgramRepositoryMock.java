package com.naturalist.plants.management;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.plants.PlantRankName;

import java.util.List;
import java.util.Set;

@MockDomainService
class PlantProgramRepositoryMock
        extends AbstractTestEntityRepository<PlantProgramName, PlantProgram, PlantProgramTestEntitySource>
        implements PlantProgramRepository {

    PlantProgramRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<PlantProgram> getByPlantName(PlantRankName plantName) {
        observer().arguments("getByPlantName", i -> i.identifier(plantName, "plantName"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(p -> plantName.equals(p.plantName()))
                .toList();
    }

    @Override
    public List<PlantProgram> getByPlantNames(Set<PlantRankName> plantNames) {
        observer().arguments("getByPlantNames", i -> i.identifierSet(plantNames, "plantNames"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(p -> plantNames.contains(p.plantName()))
                .toList();
    }
}
