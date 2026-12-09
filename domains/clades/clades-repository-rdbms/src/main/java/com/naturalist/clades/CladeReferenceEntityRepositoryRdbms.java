package com.naturalist.clades;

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
 * RDBMS adapter for {@link CladeReference}, a surrogate-UUID entity keyed by {@link CladeReferenceId}. Its clade is
 * stored as the numeric {@code clade_id}, resolved from the clade name by the mapper's nested-select on write and
 * recovered by JOIN on read. A reference to a missing clade writes zero rows (the nested-select yields none), which the
 * adapter turns into a loud {@link EntityNotFoundException}. Each write is one statement, so no transaction bean.
 */
@DomainService
class CladeReferenceEntityRepositoryRdbms
        extends AbstractEntityRepository<CladeReferenceId, CladeReference>
        implements CladeRepository.ReferenceRepository {

    private final CladeReferenceMapper mapper;

    CladeReferenceEntityRepositoryRdbms(CladeReferenceMapper mapper) {
        this.mapper = Objects.requireNonNull(mapper, "mapper");
    }

    @Override
    public List<CladeReference> getByCladeNames(Set<CladeName> clades) {
        observer().arguments("getByCladeNames", i -> i.entityNameCollection(clades, "clades"))
                .throwWhenInvalid();
        if (clades.isEmpty()) return List.of();
        return mapper.selectByCladeNames(clades.stream().map(CladeName::value).toList()).stream()
                .map(CladeReferenceDbo::toEntity)
                .toList();
    }

    @Override
    public int delete(Set<CladeReferenceId> ids) {
        observer().arguments("delete", i -> i.identifierSet(ids, "ids"))
                .throwWhenInvalid();
        if (ids.isEmpty()) return 0;
        return mapper.deleteByIds(ids.stream().map(id -> NamedValues.value(id).toString()).toList());
    }

    @Override
    protected Optional<CladeReference> doGetByName(CladeReferenceId id) {
        return Optional.ofNullable(mapper.selectById(NamedValues.value(id).toString()))
                .map(CladeReferenceDbo::toEntity);
    }

    @Override
    protected List<CladeReference> doGetByNameSet(Set<CladeReferenceId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return mapper.selectByIdSet(ids).stream().map(CladeReferenceDbo::toEntity).toList();
    }

    @Override
    protected Page<CladeReference> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<CladeReferenceDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<CladeReference> content = rows.stream().limit(pageSize).map(CladeReferenceDbo::toEntity).toList();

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
    protected void doInsert(CladeReference entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        CladeReferenceDbo dbo = CladeReferenceDbo.from(entity);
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
                .state(i -> i.atLeast(inserted, 1, "cladeKnown"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected void doUpdate(CladeReference entity) {
        CladeReferenceDbo dbo = CladeReferenceDbo.from(entity);
        Integer updated = mapper.updateById(dbo);
        observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected CladeReference doSave(CladeReference entity) {
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }
}
