package com.naturalist.arachnids;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

@MockDomainService
class ArachnidOrderRepositoryMock
        extends AbstractTestEntityRepository<ArachnidOrderName, ArachnidOrder, ArachnidOrderTestEntitySource>
        implements ArachnidRepository.OrderRepository {

    ArachnidOrderRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }
}
