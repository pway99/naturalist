package com.naturalist.zone;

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
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.zone.subzone.SubZoneName;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * RDBMS adapter for {@link SubZone} — a {@code NamedEntity} owned by a zone (real FK on the parent zone's
 * numeric id, resolved from its UUID). {@code getByZoneNames} is one {@code IN} select, never a select per zone.
 */
@DomainService
class SubZoneEntityRepositoryRdbms
        extends AbstractEntityRepository<SubZoneName, SubZone>
        implements ZoneRepository.SubZoneRepository {

    private final SubZoneMapper mapper;

    SubZoneEntityRepositoryRdbms(SubZoneMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    @Override
    protected Optional<SubZone> doGetByName(SubZoneName name) {
        return Optional.ofNullable(mapper.selectByName(NamedValues.value(name))).map(SubZoneDbo::toEntity);
    }

    @Override
    protected List<SubZone> doGetByNameSet(Set<SubZoneName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> slugs = nameSet.stream().map(SubZoneName::value).toList();
        return mapper.selectByNameSet(slugs).stream().map(SubZoneDbo::toEntity).toList();
    }

    @Override
    protected Page<SubZone> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<SubZoneDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<SubZone> content = rows.stream().limit(pageSize).map(SubZoneDbo::toEntity).toList();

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
    protected void doInsert(SubZone entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        SubZoneDbo dbo = SubZoneDbo.from(entity);
        Integer inserted;
        try {
            inserted = mapper.insert(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new PrimaryKeyConstraintException(entity);
            }
            methodObserver.noticeError("sqlInsert", e, Handling.RETHROWN);
            throw e;
        }
        methodObserver
                .state(i -> i.atLeast(inserted, 1, "parentZoneFound"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));   // parent zone absent
    }

    @Override
    protected void doUpdate(SubZone entity) {
        SubZoneDbo dbo = SubZoneDbo.from(entity);
        Integer updated = mapper.updateByName(dbo);
        observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    public List<SubZone> getByZoneNames(Set<ZoneId> zones) {
        observer().arguments("getByZoneNames", i -> i.identifierSet(zones, "zones"))
                .throwWhenInvalid();
        if (zones.isEmpty()) return List.of();
        List<String> ids = zones.stream().map(zone -> NamedValues.value(zone).toString()).toList();
        return mapper.selectByZoneIds(ids).stream().map(SubZoneDbo::toEntity).toList();
    }

    @Override
    protected SubZone doSave(SubZone entity) {
        if (mapper.selectByName(NamedValues.value(entity.name())) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }
}
