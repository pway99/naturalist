package com.naturalist.soil.observation;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.persistence.RdbmsExceptions;
import com.naturalist.soil.SoilProfileName;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * RDBMS adapter for {@link LabAnalysisInfo} — a surrogate-UUID entity with a nullable owned
 * {@code SamplingProtocol} (flattened onto three columns) and a soft {@code soilProfileName} slug
 * (no FK). {@code getBySoilProfileName} is a plain equality lookup on that slug column.
 */
@DomainService
class LabAnalysisInfoEntityRepositoryRdbms
        extends AbstractEntityRepository<LabAnalysisId, LabAnalysisInfo>
        implements LabAnalysisInfoRepository {

    private final LabAnalysisInfoMapper mapper;

    LabAnalysisInfoEntityRepositoryRdbms(LabAnalysisInfoMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    @Override
    protected Optional<LabAnalysisInfo> doGetByName(LabAnalysisId id) {
        return Optional.ofNullable(mapper.selectById(NamedValues.value(id).toString())).map(LabAnalysisInfoDbo::toEntity);
    }

    @Override
    protected List<LabAnalysisInfo> doGetByNameSet(Set<LabAnalysisId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return mapper.selectByIdSet(ids).stream().map(LabAnalysisInfoDbo::toEntity).toList();
    }

    @Override
    protected Page<LabAnalysisInfo> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<LabAnalysisInfoDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<LabAnalysisInfo> content = rows.stream().limit(pageSize).map(LabAnalysisInfoDbo::toEntity).toList();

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
    protected void doInsert(LabAnalysisInfo entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        LabAnalysisInfoDbo dbo = LabAnalysisInfoDbo.from(entity);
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
    protected void doUpdate(LabAnalysisInfo entity) {
        LabAnalysisInfoDbo dbo = LabAnalysisInfoDbo.from(entity);
        Integer updated = mapper.updateById(dbo);
        InvariantObservation rowUpdated = observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .observe(Level.WARN);
        if (rowUpdated.isNotValid()) throw new EntityNotFoundException(entity);
    }

    @Override
    protected LabAnalysisInfo doSave(LabAnalysisInfo entity) {
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }

    @Override
    public List<LabAnalysisInfo> getBySoilProfileName(SoilProfileName soilProfileName) {
        observer().arguments("getBySoilProfileName", i -> i.entityName(soilProfileName, "soilProfileName"))
                .throwWhenInvalid();
        return mapper.selectBySoilProfileName(NamedValues.value(soilProfileName)).stream()
                .map(LabAnalysisInfoDbo::toEntity).toList();
    }
}
