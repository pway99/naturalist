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

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * RDBMS adapter for {@link NutrientReading} — a surrogate-UUID entity keyed by nutrient and (soft,
 * no-FK) analysis. The three reverse lookups are plain equality/{@code IN} queries;
 * {@code getByLabAnalysisIds} resolves the whole analysis set in one batched query.
 */
@DomainService
class NutrientReadingEntityRepositoryRdbms
        extends AbstractEntityRepository<NutrientReadingId, NutrientReading>
        implements NutrientReadingRepository {

    private final NutrientReadingMapper mapper;

    NutrientReadingEntityRepositoryRdbms(NutrientReadingMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    @Override
    protected Optional<NutrientReading> doGetByName(NutrientReadingId id) {
        return Optional.ofNullable(mapper.selectById(NamedValues.value(id).toString())).map(NutrientReadingDbo::toEntity);
    }

    @Override
    protected List<NutrientReading> doGetByNameSet(Set<NutrientReadingId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return mapper.selectByIdSet(ids).stream().map(NutrientReadingDbo::toEntity).toList();
    }

    @Override
    protected Page<NutrientReading> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<NutrientReadingDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<NutrientReading> content = rows.stream().limit(pageSize).map(NutrientReadingDbo::toEntity).toList();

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
    protected void doInsert(NutrientReading entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        NutrientReadingDbo dbo = NutrientReadingDbo.from(entity);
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
    protected void doUpdate(NutrientReading entity) {
        NutrientReadingDbo dbo = NutrientReadingDbo.from(entity);
        Integer updated = mapper.updateById(dbo);
        InvariantObservation rowUpdated = observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .observe(Level.WARN);
        if (rowUpdated.isNotValid()) throw new EntityNotFoundException(entity);
    }

    @Override
    protected NutrientReading doSave(NutrientReading entity) {
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }

    @Override
    public List<NutrientReading> getByLabAnalysisId(LabAnalysisId labAnalysisId) {
        observer().arguments("getByLabAnalysisId", i -> i.identifier(labAnalysisId, "labAnalysisId"))
                .throwWhenInvalid();
        return mapper.selectByLabAnalysisId(NamedValues.value(labAnalysisId).toString()).stream()
                .map(NutrientReadingDbo::toEntity).toList();
    }

    @Override
    public List<NutrientReading> getByLabAnalysisIds(Set<LabAnalysisId> labAnalysisIds) {
        observer().arguments("getByLabAnalysisIds", i -> i.identifierSet(labAnalysisIds, "labAnalysisIds"))
                .throwWhenInvalid();
        if (labAnalysisIds.isEmpty()) return List.of();
        List<String> ids = labAnalysisIds.stream().map(id -> NamedValues.value(id).toString()).toList();
        return mapper.selectByLabAnalysisIds(ids).stream().map(NutrientReadingDbo::toEntity).toList();
    }

    @Override
    public List<NutrientReading> getByNutrientName(NutrientName nutrientName) {
        observer().arguments("getByNutrientName", i -> i.entityName(nutrientName, "nutrientName"))
                .throwWhenInvalid();
        return mapper.selectByNutrientName(NamedValues.value(nutrientName)).stream()
                .map(NutrientReadingDbo::toEntity).toList();
    }
}
