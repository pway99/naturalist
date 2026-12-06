package com.naturalist.arachnids;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.util.List;

@MockDomainService
class ArachnidFamilyRepositoryMock
        extends AbstractTestEntityRepository<ArachnidFamilyName, ArachnidFamily, ArachnidFamilyTestEntitySource>
        implements ArachnidRepository.FamilyRepository {

    ArachnidFamilyRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<ArachnidFamily> getByOrderName(ArachnidOrderName orderName) {
        observer().arguments("getByOrderName", i -> i.entityName(orderName, "orderName"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(f -> orderName.equals(f.orderName()))
                .toList();
    }
}
