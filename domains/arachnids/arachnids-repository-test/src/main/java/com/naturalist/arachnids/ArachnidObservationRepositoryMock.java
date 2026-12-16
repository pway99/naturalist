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
    public void deleteAll(Set<ArachnidObservationId> ids) {
        observer().arguments("deleteAll", i -> i
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        // load the image source first, so its rows still under these observations are seen, as the database's own key would
        database.getNamed(ArachnidImageTestEntitySource.class);
        testEntitySource().delete(Set.copyOf(ids));
    }
}
