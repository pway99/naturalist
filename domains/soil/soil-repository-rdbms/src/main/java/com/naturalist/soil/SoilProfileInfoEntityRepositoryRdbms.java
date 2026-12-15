package com.naturalist.soil;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.persistence.RdbmsExceptions;
import com.naturalist.zone.ZoneId;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * RDBMS adapter for {@link SoilProfileInfo} — a flat, reference-free {@code NamedEntity} (the zone's UUID and
 * the sub-zone slug are stored flat, no FK). {@code id} is DB-generated; identity at the port is the slug.
 * Mirrors the library {@code Concept} adapter directly.
 */
@DomainService
class SoilProfileInfoEntityRepositoryRdbms
        extends AbstractEntityRepository<SoilProfileName, SoilProfileInfo>
        implements SoilProfileInfoRepository {

    private final SoilProfileInfoMapper mapper;

    SoilProfileInfoEntityRepositoryRdbms(SoilProfileInfoMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    @Override
    protected Optional<SoilProfileInfo> doGetByName(SoilProfileName name) {
        return Optional.ofNullable(mapper.selectByName(NamedValues.value(name))).map(SoilProfileInfoDbo::toEntity);
    }

    @Override
    protected List<SoilProfileInfo> doGetByNameSet(Set<SoilProfileName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> slugs = nameSet.stream().map(SoilProfileName::value).toList();
        return mapper.selectByNameSet(slugs).stream().map(SoilProfileInfoDbo::toEntity).toList();
    }

    @Override
    public List<SoilProfileInfo> getByZoneNames(Set<ZoneId> zones) {
        observer().arguments("getByZoneNames", i -> i.identifierSet(zones, "zones"))
                .throwWhenInvalid();
        if (zones.isEmpty()) return List.of();
        List<String> ids = zones.stream().map(zone -> NamedValues.value(zone).toString()).toList();
        return mapper.selectByZoneIds(ids).stream().map(SoilProfileInfoDbo::toEntity).toList();
    }

    @Override
    protected Page<SoilProfileInfo> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<SoilProfileInfoDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<SoilProfileInfo> content = rows.stream().limit(pageSize).map(SoilProfileInfoDbo::toEntity).toList();

        int pagesAheadKnown = 0;
        boolean moreBeyondLookahead = immediateMore;
        if (request.lookahead() > 0 && immediateMore) {
            int window = request.lookahead() * pageSize + 1;
            int beyond = mapper.countInWindow(request.offset() + pageSize, window);
            pagesAheadKnown = Math.min(request.lookahead(), (beyond + pageSize - 1) / pageSize);
            moreBeyondLookahead = beyond > request.lookahead() * pageSize;
        } else if (request.lookahead() > 0) {
            moreBeyondLookahead = false;
        }
        return new Page<>(content, request.pageNumber(), pageSize, pagesAheadKnown, moreBeyondLookahead);
    }

    @Override
    protected void doInsert(SoilProfileInfo entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        SoilProfileInfoDbo dbo = SoilProfileInfoDbo.from(entity);
        try {
            mapper.insert(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new PrimaryKeyConstraintException(entity);
            }
            methodObserver.noticeError("sqlInsert", e, Handling.RETHROWN);
            throw e;
        }
    }

    @Override
    protected void doUpdate(SoilProfileInfo entity) {
        SoilProfileInfoDbo dbo = SoilProfileInfoDbo.from(entity);
        Integer updated = mapper.updateByName(dbo);
        observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected SoilProfileInfo doSave(SoilProfileInfo entity) {
        if (mapper.selectByName(NamedValues.value(entity.name())) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }
}
