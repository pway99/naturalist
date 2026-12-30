package com.naturalist.vertebrates;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observation.OrganismObservation;

import java.util.Set;

@MockDomainService
class VertebrateObservationRepositoryMock
        extends AbstractTestEntityRepository<VertebrateObservationId, OrganismObservation<VertebrateObservationId, VertebrateRankName>, VertebrateObservationTestEntitySource>
        implements VertebrateRepository.ObservationRepository {

    private final NaturalistDatabase database;

    VertebrateObservationRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
        this.database = naturalistDatabase;
    }

    @Override
    public void deleteAll(Set<VertebrateObservationId> ids) {
        observer().arguments("deleteAll", i -> i
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        // load the image source first, so its rows still under these observations are seen, as the database's own key would
        database.getNamed(VertebrateImageTestEntitySource.class);
        testEntitySource().delete(Set.copyOf(ids));
    }
}
