package com.naturalist.library;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.exception.UniqueConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.persistence.RdbmsExceptions;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** RDBMS adapter for {@link ReferenceSite}, a surrogate-UUID entity with one row per host. */
@DomainService
class ReferenceSiteEntityRepositoryRdbms
        extends AbstractEntityRepository<ReferenceSiteId, ReferenceSite>
        implements ReferenceSiteRepository {

    /** The schema's one-site-per-host constraint ({@code schema/library.sql}). */
    private static final String HOST = "reference_site_host";

    private final ReferenceSiteMapper mapper;

    ReferenceSiteEntityRepositoryRdbms(ReferenceSiteMapper mapper) {
        this.mapper = Objects.requireNonNull(mapper, "mapper");
    }

    @Override
    protected Optional<ReferenceSite> doGetByName(ReferenceSiteId id) {
        return Optional.ofNullable(mapper.selectById(NamedValues.value(id).toString())).map(ReferenceSiteDbo::toEntity);
    }

    @Override
    protected List<ReferenceSite> doGetByNameSet(Set<ReferenceSiteId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return mapper.selectByIdSet(ids).stream().map(ReferenceSiteDbo::toEntity).toList();
    }

    @Override
    protected Page<ReferenceSite> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<ReferenceSiteDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<ReferenceSite> content = rows.stream().limit(pageSize).map(ReferenceSiteDbo::toEntity).toList();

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
    protected void doInsert(ReferenceSite entity) {
        ReferenceSiteDbo dbo = ReferenceSiteDbo.from(entity);
        try {
            mapper.insert(dbo);
        } catch (RuntimeException e) {
            MethodObserver methodObserver = observer().forMethod("doInsert");
            if (RdbmsExceptions.isUniqueViolation(e, HOST)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new UniqueConstraintException(entity, "host", entity.host());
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
    protected void doUpdate(ReferenceSite entity) {
        Integer updated = mapper.updateById(ReferenceSiteDbo.from(entity));
        observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected ReferenceSite doSave(ReferenceSite entity) {
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) {
            doUpdate(entity);
            return entity;
        }
        // a host already listed keeps its one site, under its own id
        ReferenceSiteDbo existing = mapper.selectByHost(NamedValues.value(entity.host()));
        if (existing != null) {
            return existing.toEntity();
        }
        doInsert(entity);
        return entity;
    }

    @Override
    public List<ReferenceSite> getAll() {
        return mapper.selectAll().stream().map(ReferenceSiteDbo::toEntity).toList();
    }

    @Override
    public void delete(ReferenceSiteId id) {
        observer().arguments("delete", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        mapper.deleteById(NamedValues.value(id).toString());
    }
}
