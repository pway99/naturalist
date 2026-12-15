package com.naturalist.garden;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;

import java.util.Objects;
import java.util.Optional;

/**
 * Thin adapter for {@link PlantedZoneQuery}: observe, dispatch, delegate to the aggregate factory
 * (ADR-010).
 * <p>
 * Factory-backed query bean: {@link PlantedZoneFactory} is itself {@code @DomainService}, so it is
 * injected here like any other collaborator.
 */
@DomainService
class PlantedZoneQueryImpl implements PlantedZoneQuery {

    private static final Observer observer = Observer.forClass(PlantedZoneQueryImpl.class);
    private final PlantedZoneFactory factory;

    PlantedZoneQueryImpl(PlantedZoneFactory factory) {
        Objects.requireNonNull(factory, "factory");
        this.factory = factory;
    }

    @Override
    public Optional<PlantedZone> getByZoneName(ZoneId zone) {
        observer.arguments("getByZoneName", i -> i.entityId(zone, "zone"))
                .throwWhenInvalid();
        return factory.buildByZoneName(zone);
    }

    @Override
    public Optional<PlantedZone> getBySubZoneName(ZoneId zone, SubZoneName subZoneName) {
        observer.arguments("getBySubZoneName", i -> i
                .entityId(zone, "zone")
                .entityName(subZoneName, "subZoneName"))
                .throwWhenInvalid();
        return factory.buildBySubZoneName(zone, subZoneName);
    }
}
