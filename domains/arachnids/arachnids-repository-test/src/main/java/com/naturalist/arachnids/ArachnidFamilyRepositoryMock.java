package com.naturalist.arachnids;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.util.List;
import java.util.Set;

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

    @Override
    public List<ArachnidFamily> getByOrderNames(Set<ArachnidOrderName> orderNames) {
        observer().arguments("getByOrderNames", i -> i.entityNameCollection(orderNames, "orderNames"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(f -> orderNames.contains(f.orderName()))
                .toList();
    }
}
