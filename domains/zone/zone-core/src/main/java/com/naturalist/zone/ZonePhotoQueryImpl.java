package com.naturalist.zone;

import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.zone.ZoneEntityCollections.ZonePhotoCollection;

import java.util.Set;

/**
 * Thin adapter for {@link ZoneQuery.PhotoQuery}: observe, dispatch, delegate (ADR-010).
 */
@DomainService
class ZonePhotoQueryImpl
        extends AbstractEntityQuery<ZonePhotoId, ZonePhoto, ZonePhotoCollection, ZoneRepository.PhotoRepository>
        implements ZoneQuery.PhotoQuery {

    ZonePhotoQueryImpl(ZoneRepository.PhotoRepository repository) {
        super(repository);
    }

    @Override
    public ZonePhotoCollection findByNameSet(Set<ZonePhotoId> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return ZonePhotoCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public ZonePhotoCollection forZone(ZoneId zone) {
        observer().arguments("forZone", i -> i
                .entityId(zone, "zone"))
                .throwWhenInvalid();
        return ZonePhotoCollection.of(repository().getByZone(zone));
    }
}
