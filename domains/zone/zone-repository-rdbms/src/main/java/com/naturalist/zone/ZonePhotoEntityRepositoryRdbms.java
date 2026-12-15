package com.naturalist.zone;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.persistence.RdbmsExceptions;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * RDBMS adapter for {@link ZonePhoto} — a surrogate-UUID {@code Entity} with a real foreign key to its zone's numeric
 * id, resolved from the zone's UUID in SQL. {@code getByZone} is one ordered select; a photo of an unknown zone writes
 * no row and is refused as a {@link ForeignKeyConstraintException}, as the in-memory source refuses it.
 */
@DomainService
class ZonePhotoEntityRepositoryRdbms
        extends AbstractEntityRepository<ZonePhotoId, ZonePhoto>
        implements ZoneRepository.PhotoRepository {

    private final ZonePhotoMapper mapper;

    ZonePhotoEntityRepositoryRdbms(ZonePhotoMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    @Override
    protected Optional<ZonePhoto> doGetByName(ZonePhotoId id) {
        return Optional.ofNullable(mapper.selectById(NamedValues.value(id).toString())).map(ZonePhotoDbo::toEntity);
    }

    @Override
    protected List<ZonePhoto> doGetByNameSet(Set<ZonePhotoId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return mapper.selectByIdSet(ids).stream().map(ZonePhotoDbo::toEntity).toList();
    }

    @Override
    protected Page<ZonePhoto> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<ZonePhotoDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<ZonePhoto> content = rows.stream().limit(pageSize).map(ZonePhotoDbo::toEntity).toList();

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
    protected void doInsert(ZonePhoto entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        ZonePhotoDbo dbo = ZonePhotoDbo.from(entity);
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
                .state(i -> i.atLeast(inserted, 1, "zoneFound"))
                .throwWhenInvalid(() -> new ForeignKeyConstraintException(entity, "zone", entity.zone()));
    }

    @Override
    protected void doUpdate(ZonePhoto entity) {
        ZonePhotoDbo dbo = ZonePhotoDbo.from(entity);
        Integer updated = mapper.updateById(dbo);
        observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected ZonePhoto doSave(ZonePhoto entity) {
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }

    @Override
    public List<ZonePhoto> getByZone(ZoneId zone) {
        observer().arguments("getByZone", i -> i
                .entityId(zone, "zone"))
                .throwWhenInvalid();
        return mapper.selectByZone(NamedValues.value(zone).toString()).stream().map(ZonePhotoDbo::toEntity).toList();
    }

    @Override
    public void delete(ZonePhotoId id) {
        observer().arguments("delete", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        mapper.deleteById(NamedValues.value(id).toString());
    }
}
