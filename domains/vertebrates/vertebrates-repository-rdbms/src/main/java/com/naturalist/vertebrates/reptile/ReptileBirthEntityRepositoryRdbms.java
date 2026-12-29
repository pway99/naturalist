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
import com.naturalist.vertebrates.ReptileBirthId;
import com.naturalist.vertebrates.VertebrateRankName;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** RDBMS adapter for {@link ReptileBirth}, a single row with no children. */
@DomainService
class ReptileBirthEntityRepositoryRdbms
        extends AbstractEntityRepository<ReptileBirthId, ReptileBirth>
        implements ReptileRepository.BirthRepository {

    private final ReptileBirthMapper mapper;

    ReptileBirthEntityRepositoryRdbms(ReptileBirthMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    protected Optional<ReptileBirth> doGetByName(ReptileBirthId id) {
        return Optional.ofNullable(mapper.selectById(NamedValues.value(id).toString())).map(ReptileBirthDbo::toEntity);
    }

    @Override
    protected List<ReptileBirth> doGetByNameSet(Set<ReptileBirthId> ids) {
        if (ids.isEmpty()) return List.of();
        List<ReptileBirthDbo> rows = mapper.selectByIdSet(ids.stream().map(id -> NamedValues.value(id).toString()).toList());
        return rows.stream().map(ReptileBirthDbo::toEntity).toList();
    }

    @Override
    protected Page<ReptileBirth> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<ReptileBirthDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<ReptileBirthDbo> onThisPage = rows.stream().limit(pageSize).toList();
        List<ReptileBirth> content = onThisPage.stream().map(ReptileBirthDbo::toEntity).toList();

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
    protected void doInsert(ReptileBirth entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        ReptileBirthDbo row = ReptileBirthDbo.from(entity);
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
    protected void doUpdate(ReptileBirth entity) {
        Integer updated = mapper.updateById(ReptileBirthDbo.from(entity));
        observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected ReptileBirth doSave(ReptileBirth entity) {
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }

    @Override
    public List<ReptileBirth> getBySubjects(Set<VertebrateRankName> subjects) {
        observer().arguments("getBySubjects", i -> i
                .identifierSet(subjects, "subjects"))
                .throwWhenInvalid();
        if (subjects.isEmpty()) return List.of();
        List<ReptileBirthDbo> rows = mapper.selectBySubjects(subjects.stream().map(RankCriteria::of).toList());
        return rows.stream().map(ReptileBirthDbo::toEntity).toList();
    }
}
