package com.naturalist.arachnids;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.util.List;

@MockDomainService
class ArachnidGenusRepositoryMock
        extends AbstractTestEntityRepository<ArachnidGenusName, ArachnidGenus, ArachnidGenusTestEntitySource>
        implements ArachnidRepository.GenusRepository {

    ArachnidGenusRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<ArachnidGenus> getByFamilyName(ArachnidFamilyName familyName) {
        observer().arguments("getByFamilyName", i -> i.entityName(familyName, "familyName"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(g -> familyName.equals(g.familyName()))
                .toList();
    }
}
