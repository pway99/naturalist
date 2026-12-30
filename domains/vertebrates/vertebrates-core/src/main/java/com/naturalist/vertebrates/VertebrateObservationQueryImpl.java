package com.naturalist.vertebrates;

import com.naturalist.vertebrates.VertebrateEntityCollections.ObservationCollection;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observation.OrganismObservation;

import java.util.Set;

@DomainService
class VertebrateObservationQueryImpl
        extends AbstractEntityQuery<
        VertebrateObservationId,
        OrganismObservation<VertebrateObservationId, VertebrateRankName>,
        ObservationCollection,
        VertebrateRepository.ObservationRepository>
        implements VertebrateQuery.ObservationQuery {

    VertebrateObservationQueryImpl(VertebrateRepository.ObservationRepository repository) {
        super(repository);
    }

    @Override
    public ObservationCollection findByNameSet(Set<VertebrateObservationId> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return ObservationCollection.of(repository().getByEntityNameSet(names));
    }
}
