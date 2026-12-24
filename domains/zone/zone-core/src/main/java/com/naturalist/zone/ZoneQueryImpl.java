package com.naturalist.zone;

import com.naturalist.infrastructure.DomainService;


/**
 * The {@link ZoneQuery} namespace: hands out the nested queries and does nothing else.
 */
@DomainService
class ZoneQueryImpl implements ZoneQuery {

    private final InfoQuery infoQuery;
    private final SubZoneQuery subZoneQuery;
    private final PhotoQuery photoQuery;

    ZoneQueryImpl(InfoQuery infoQuery, SubZoneQuery subZoneQuery, PhotoQuery photoQuery) {
        this.infoQuery = infoQuery;
        this.subZoneQuery = subZoneQuery;
        this.photoQuery = photoQuery;
    }

    @Override
    public InfoQuery info() {
        return infoQuery;
    }

    @Override
    public SubZoneQuery subZones() {
        return subZoneQuery;
    }

    @Override
    public PhotoQuery photos() {
        return photoQuery;
    }
}
