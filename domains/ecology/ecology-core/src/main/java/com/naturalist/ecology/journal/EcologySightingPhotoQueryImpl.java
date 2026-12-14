package com.naturalist.ecology.journal;

import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.journal.JournalEntityCollections.SightingPhotoCollection;
import com.naturalist.infrastructure.DomainService;

import java.util.Set;

/**
 * Thin adapter for {@link JournalQuery.SightingPhotoQuery}: observe, dispatch, delegate (ADR-010).
 */
@DomainService
class EcologySightingPhotoQueryImpl
        extends AbstractEntityQuery<SightingPhotoId, SightingPhoto, SightingPhotoCollection,
        JournalRepository.SightingPhotoRepository>
        implements JournalQuery.SightingPhotoQuery {

    EcologySightingPhotoQueryImpl(JournalRepository.SightingPhotoRepository repository) {
        super(repository);
    }

    @Override
    public SightingPhotoCollection findByNameSet(Set<SightingPhotoId> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return SightingPhotoCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public SightingPhotoCollection forSightings(Set<SightingId> sightings) {
        observer().arguments("forSightings", i -> i
                .identifierSet(sightings, "sightings"))
                .throwWhenInvalid();
        return SightingPhotoCollection.of(repository().getBySightings(sightings));
    }
}
