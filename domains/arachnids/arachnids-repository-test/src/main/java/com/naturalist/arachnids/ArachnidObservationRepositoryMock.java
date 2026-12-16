package com.naturalist.arachnids;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observation.OrganismObservation;

import java.util.Set;

@MockDomainService
class ArachnidObservationRepositoryMock
        extends AbstractTestEntityRepository<ArachnidObservationId, OrganismObservation<ArachnidObservationId, ArachnidRankName>, ArachnidObservationTestEntitySource>
        implements ArachnidRepository.ObservationRepository {

    private final NaturalistDatabase database;

    ArachnidObservationRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
        this.database = naturalistDatabase;
    }

    @Override
    public void delete(ArachnidObservationId id) {
        observer().arguments("delete", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        // load the image source first, so its rows still under this observation are seen, as the database's own key would
        database.getNamed(ArachnidImageTestEntitySource.class);
        testEntitySource().delete(Set.of(id));
    }
}
