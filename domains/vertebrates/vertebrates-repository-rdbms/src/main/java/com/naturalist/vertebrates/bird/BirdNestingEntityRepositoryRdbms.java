package com.naturalist.vertebrates.bird;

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
import com.naturalist.vertebrates.BirdNestingId;
import com.naturalist.vertebrates.VertebrateRankName;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** RDBMS adapter for {@link BirdNesting}, a single row with no children. */
@DomainService
class BirdNestingEntityRepositoryRdbms
        extends AbstractEntityRepository<BirdNestingId, BirdNesting>
        implements BirdNestingRepository {

    private final BirdNestingMapper mapper;

    BirdNestingEntityRepositoryRdbms(BirdNestingMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    protected Optional<BirdNesting> doGetByName(BirdNestingId id) {
        return Optional.ofNullable(mapper.selectById(NamedValues.value(id).toString())).map(BirdNestingDbo::toEntity);
    }

    @Override
    protected List<BirdNesting> doGetByNameSet(Set<BirdNestingId> ids) {
        if (ids.isEmpty()) return List.of();
        List<BirdNestingDbo> rows = mapper.selectByIdSet(ids.stream().map(id -> NamedValues.value(id).toString()).toList());
        return rows.stream().map(BirdNestingDbo::toEntity).toList();
    }

    @Override
    protected Page<BirdNesting> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<BirdNestingDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<BirdNestingDbo> onThisPage = rows.stream().limit(pageSize).toList();
        List<BirdNesting> content = onThisPage.stream().map(BirdNestingDbo::toEntity).toList();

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
    protected void doInsert(BirdNesting entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        BirdNestingDbo row = BirdNestingDbo.from(entity);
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
    protected void doUpdate(BirdNesting entity) {
        Integer updated = mapper.updateById(BirdNestingDbo.from(entity));
        observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected BirdNesting doSave(BirdNesting entity) {
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }

    @Override
    public List<BirdNesting> getBySubjects(Set<VertebrateRankName> subjects) {
        observer().arguments("getBySubjects", i -> i
                .identifierSet(subjects, "subjects"))
                .throwWhenInvalid();
        if (subjects.isEmpty()) return List.of();
        List<BirdNestingDbo> rows = mapper.selectBySubjects(subjects.stream().map(RankCriteria::of).toList());
        return rows.stream().map(BirdNestingDbo::toEntity).toList();
    }
}
