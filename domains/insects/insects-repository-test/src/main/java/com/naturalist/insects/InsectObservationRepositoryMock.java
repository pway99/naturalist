package com.naturalist.insects;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.naturalist.NaturalistName;

import java.util.List;
import java.util.Set;
import com.naturalist.observation.OrganismObservation;

@MockDomainService
class InsectObservationRepositoryMock
        extends AbstractTestEntityRepository<InsectObservationId, OrganismObservation<InsectObservationId, InsectRankName>, InsectObservationTestEntitySource>
        implements InsectRepository.ObservationRepository {

    private final NaturalistDatabase database;

    InsectObservationRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
        this.database = naturalistDatabase;
    }

    @Override
    public List<OrganismObservation<InsectObservationId, InsectRankName>> getByNaturalist(NaturalistName observedBy) {
        observer().arguments("getByNaturalist", i -> i.identifier(observedBy, "observedBy"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(o -> observedBy.equals(o.observedBy()))
                .toList();
    }

    @Override
    public List<OrganismObservation<InsectObservationId, InsectRankName>> getByNaturalistAndSubjects(NaturalistName observedBy, Set<InsectRankName> subjects) {
        observer().arguments("getByNaturalistAndSubjects", i -> i
                .identifier(observedBy, "observedBy")
                .identifierSet(subjects, "subjects"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(o -> observedBy.equals(o.observedBy()) && o.subject() != null && subjects.contains(o.subject()))
                .toList();
    }

    @Override
    public void deleteAll(Set<InsectObservationId> ids) {
        observer().arguments("deleteAll", i -> i
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        // load the image source first, so its rows still under these observations are seen, as the database's own key would
        database.getNamed(InsectImageTestEntitySource.class);
        testEntitySource().delete(Set.copyOf(ids));
    }
}
