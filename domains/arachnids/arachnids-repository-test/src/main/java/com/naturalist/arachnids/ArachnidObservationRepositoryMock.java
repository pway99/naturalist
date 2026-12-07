package com.naturalist.arachnids;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observation.OrganismObservation;

@MockDomainService
class ArachnidObservationRepositoryMock
        extends AbstractTestEntityRepository<ArachnidObservationId, OrganismObservation<ArachnidObservationId, ArachnidRankName>, ArachnidObservationTestEntitySource>
        implements ArachnidRepository.ObservationRepository {

    ArachnidObservationRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }
}
