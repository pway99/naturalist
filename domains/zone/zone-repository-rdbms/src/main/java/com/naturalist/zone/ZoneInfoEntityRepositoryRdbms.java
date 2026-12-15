package com.naturalist.zone;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.exception.UniqueConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.persistence.RdbmsExceptions;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * RDBMS adapter for {@link ZoneInfo} — a flat {@code Entity}; identity at the port is the zone's UUIDv7 (the unique
 * {@code zone_id} column; the numeric id is DB-internal). {@code getAll} is one ordered select: a garden has a handful of zones.
 */
@DomainService
class ZoneInfoEntityRepositoryRdbms
        extends AbstractEntityRepository<ZoneId, ZoneInfo>
        implements ZoneRepository.InfoRepository {

    /**
     * The unique index {@code (owner_name, lower(name))} in {@code schema/zone.sql}: a name is unique per owner
     * whatever its case.
     */
    private static final String OWNER_NAME = "zone_info_owner_name_key";

    private final ZoneInfoMapper mapper;

    ZoneInfoEntityRepositoryRdbms(ZoneInfoMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    @Override
    protected Optional<ZoneInfo> doGetByName(ZoneId id) {
        return Optional.ofNullable(mapper.selectByZoneId(NamedValues.value(id).toString())).map(ZoneInfoDbo::toEntity);
    }

    @Override
    protected List<ZoneInfo> doGetByNameSet(Set<ZoneId> idSet) {
        if (idSet.isEmpty()) return List.of();
        List<String> ids = idSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return mapper.selectByZoneIds(ids).stream().map(ZoneInfoDbo::toEntity).toList();
    }

    @Override
    protected Page<ZoneInfo> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<ZoneInfoDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<ZoneInfo> content = rows.stream().limit(pageSize).map(ZoneInfoDbo::toEntity).toList();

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
    protected void doInsert(ZoneInfo entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        ZoneInfoDbo dbo = ZoneInfoDbo.from(entity);
        try {
            mapper.insert(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e, OWNER_NAME)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new UniqueConstraintException(entity, "owner+name", entity.owner() + ":" + entity.name());
            }
            if (RdbmsExceptions.isUniqueViolation(e)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new PrimaryKeyConstraintException(entity);
            }
            methodObserver.noticeError("sqlInsert", e, Handling.RETHROWN);
            throw e;
        }
    }

    @Override
    protected void doUpdate(ZoneInfo entity) {
        MethodObserver methodObserver = observer().forMethod("doUpdate");
        ZoneInfoDbo dbo = ZoneInfoDbo.from(entity);
        Integer updated;
        try {
            updated = mapper.updateByZoneId(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e, OWNER_NAME)) {
                methodObserver.noticeError("sqlUpdate", e, Handling.WRAPPED);
                throw new UniqueConstraintException(entity, "owner+name", entity.owner() + ":" + entity.name());
            }
            methodObserver.noticeError("sqlUpdate", e, Handling.RETHROWN);
            throw e;
        }
        methodObserver.state(i -> i
                .atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    public List<ZoneInfo> getAll() {
        return mapper.selectAll().stream().map(ZoneInfoDbo::toEntity).toList();
    }

    @Override
    public List<ZoneInfo> getVisibleTo(NaturalistName naturalist) {
        observer().arguments("getVisibleTo", i -> i.entityName(naturalist, "naturalist"))
                .throwWhenInvalid();
        return mapper.selectVisibleTo(NamedValues.value(naturalist)).stream().map(ZoneInfoDbo::toEntity).toList();
    }

    @Override
    public @Nullable ZoneInfo findByOwnerAndName(NaturalistName owner, ZoneName name) {
        observer().arguments("findByOwnerAndName", i -> i
                .entityName(owner, "owner")
                .namedValue(name, "name"))
                .throwWhenInvalid();
        ZoneInfoDbo found = mapper.selectByOwnerAndName(NamedValues.value(owner), NamedValues.value(name));
        return found == null ? null : found.toEntity();
    }

    @Override
    protected ZoneInfo doSave(ZoneInfo entity) {
        if (mapper.selectByZoneId(NamedValues.value(entity.id()).toString()) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }
}
