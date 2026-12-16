package com.naturalist.photos;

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

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * RDBMS adapter for {@link Photo} — a surrogate-UUID {@code Entity} with no foreign key: its owner is a soft
 * reference to the naturalists domain.
 */
@DomainService
class PhotoEntityRepositoryRdbms
        extends AbstractEntityRepository<PhotoId, Photo>
        implements PhotoRepository {

    private final PhotoMapper mapper;

    PhotoEntityRepositoryRdbms(PhotoMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    @Override
    protected Optional<Photo> doGetByName(PhotoId id) {
        return Optional.ofNullable(mapper.selectById(NamedValues.value(id).toString())).map(PhotoDbo::toEntity);
    }

    @Override
    protected List<Photo> doGetByNameSet(Set<PhotoId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return mapper.selectByIdSet(ids).stream().map(PhotoDbo::toEntity).toList();
    }

    @Override
    protected Page<Photo> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<PhotoDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<Photo> content = rows.stream().limit(pageSize).map(PhotoDbo::toEntity).toList();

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
    protected void doInsert(Photo entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        PhotoDbo dbo = PhotoDbo.from(entity);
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
    protected void doUpdate(Photo entity) {
        PhotoDbo dbo = PhotoDbo.from(entity);
        Integer updated = mapper.updateById(dbo);
        observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected Photo doSave(Photo entity) {
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }

    @Override
    public void delete(PhotoId id) {
        observer().arguments("delete", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        mapper.deleteById(NamedValues.value(id).toString());
    }

    @Override
    public void deleteAll(Set<PhotoId> ids) {
        observer().arguments("deleteAll", i -> i
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        if (ids.isEmpty()) return;
        mapper.deleteByIdSet(ids.stream().map(id -> NamedValues.value(id).toString()).toList());
    }
}
