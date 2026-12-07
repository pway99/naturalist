package com.naturalist.arachnids;

import com.naturalist.arachnids.ArachnidEntityCollections.ObservationCollection;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observation.OrganismObservation;

import java.util.Set;

@DomainService
class ArachnidObservationQueryImpl
        extends AbstractEntityQuery<
        ArachnidObservationId,
        OrganismObservation<ArachnidObservationId, ArachnidRankName>,
        ObservationCollection,
        ArachnidRepository.ObservationRepository>
        implements ArachnidQuery.ObservationQuery {

    ArachnidObservationQueryImpl(ArachnidRepository.ObservationRepository repository) {
        super(repository);
    }

    @Override
    public ObservationCollection findByNameSet(Set<ArachnidObservationId> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return ObservationCollection.of(repository().getByEntityNameSet(names));
    }
}
