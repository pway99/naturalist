package com.naturalist.vertebrates.reptile;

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
import com.naturalist.taxonomy.RankCriteria;
import com.naturalist.vertebrates.ReptileVenomId;
import com.naturalist.vertebrates.VertebrateRankName;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** RDBMS adapter for {@link ReptileVenom}, a single row with no children. */
@DomainService
class ReptileVenomEntityRepositoryRdbms
        extends AbstractEntityRepository<ReptileVenomId, ReptileVenom>
        implements ReptileRepository.VenomRepository {

    private final ReptileVenomMapper mapper;

    ReptileVenomEntityRepositoryRdbms(ReptileVenomMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    protected Optional<ReptileVenom> doGetByName(ReptileVenomId id) {
        return Optional.ofNullable(mapper.selectById(NamedValues.value(id).toString())).map(ReptileVenomDbo::toEntity);
    }

    @Override
    protected List<ReptileVenom> doGetByNameSet(Set<ReptileVenomId> ids) {
        if (ids.isEmpty()) return List.of();
        List<ReptileVenomDbo> rows = mapper.selectByIdSet(ids.stream().map(id -> NamedValues.value(id).toString()).toList());
        return rows.stream().map(ReptileVenomDbo::toEntity).toList();
    }

    @Override
    protected Page<ReptileVenom> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<ReptileVenomDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<ReptileVenomDbo> onThisPage = rows.stream().limit(pageSize).toList();
        List<ReptileVenom> content = onThisPage.stream().map(ReptileVenomDbo::toEntity).toList();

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
    protected void doInsert(ReptileVenom entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        ReptileVenomDbo row = ReptileVenomDbo.from(entity);
        try {
            mapper.insert(row);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new PrimaryKeyConstraintException(entity, e);
            }
            methodObserver.noticeError("sqlInsert", e, Handling.RETHROWN);
            throw e;
        }
    }

    @Override
    protected void doUpdate(ReptileVenom entity) {
        Integer updated = mapper.updateById(ReptileVenomDbo.from(entity));
        observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected ReptileVenom doSave(ReptileVenom entity) {
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }

    @Override
    public List<ReptileVenom> getBySubjects(Set<VertebrateRankName> subjects) {
        observer().arguments("getBySubjects", i -> i
                .identifierSet(subjects, "subjects"))
                .throwWhenInvalid();
        if (subjects.isEmpty()) return List.of();
        List<ReptileVenomDbo> rows = mapper.selectBySubjects(subjects.stream().map(RankCriteria::of).toList());
        return rows.stream().map(ReptileVenomDbo::toEntity).toList();
    }
}
