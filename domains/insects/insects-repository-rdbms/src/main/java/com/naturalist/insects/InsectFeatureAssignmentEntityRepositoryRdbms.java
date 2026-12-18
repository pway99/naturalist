package com.naturalist.insects;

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
import com.naturalist.taxonomy.OrganismFeatureAssignment;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * RDBMS adapter for the insect feature assignment — the kernel generic
 * {@link OrganismFeatureAssignment} keyed by {@link InsectFeatureAssignmentId}. The {@code feature_id}
 * is a direct within-insects FK to {@code insect_feature(id)} (no name indirection); the polymorphic
 * rank is stored as a {@code (rank, rank_name)} pair. Both the {@code UNIQUE(feature_id, rank_name)}
 * composite and the PK surface a duplicate insert as {@link PrimaryKeyConstraintException}. The
 * set-based {@link #getByRankNames} resolves the whole rank set in a single batched query, so it is
 * never an N+1.
 */
@DomainService
class InsectFeatureAssignmentEntityRepositoryRdbms
        extends AbstractEntityRepository<InsectFeatureAssignmentId,
        OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>>
        implements InsectRepository.FeatureAssignmentRepository {

    private final InsectFeatureAssignmentMapper mapper;

    InsectFeatureAssignmentEntityRepositoryRdbms(InsectFeatureAssignmentMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    @Override
    protected Optional<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>>
    doGetByName(InsectFeatureAssignmentId id) {
        return Optional.ofNullable(mapper.selectById(NamedValues.value(id).toString()))
                .map(InsectFeatureAssignmentDbo::toEntity);
    }

    @Override
    protected List<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>>
    doGetByNameSet(Set<InsectFeatureAssignmentId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return mapper.selectByIdSet(ids).stream().map(InsectFeatureAssignmentDbo::toEntity).toList();
    }

    @Override
    protected Page<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>>
    doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<InsectFeatureAssignmentDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>> content = rows.stream().limit(pageSize).map(InsectFeatureAssignmentDbo::toEntity).toList();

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
    protected void doInsert(OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName> entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        InsectFeatureAssignmentDbo dbo = InsectFeatureAssignmentDbo.from(entity);
        try {
            mapper.insert(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new PrimaryKeyConstraintException(entity);
            }
            methodObserver.noticeError("sqlInsert", e, Handling.RETHROWN);
            throw e;   // FK violation (missing feature) propagates — the DB enforces it
        }
    }

    @Override
    protected void doUpdate(OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName> entity) {
        InsectFeatureAssignmentDbo dbo = InsectFeatureAssignmentDbo.from(entity);
        Integer updated = mapper.updateById(dbo);
        observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>
    doSave(OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName> entity) {
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) {
            doUpdate(entity);
            return entity;
        }
        // a feature is assigned to a rank once: a pair already stored is that row, kept under its own id with the
        // incoming ordinal, as the in-memory store's save does
        InsectFeatureAssignmentDbo samePair = mapper.selectByFeatureAndRankName(
                NamedValues.value(entity.featureId()).toString(), entity.rankName().value());
        if (samePair != null) {
            OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName> stored =
                    OrganismFeatureAssignment.of(samePair.toEntity().id(), entity.featureId(), entity.rankName(),
                            entity.ordinal());
            doUpdate(stored);
            return stored;
        }
        doInsert(entity);
        return entity;
    }

    @Override
    public List<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>>
    getByRankName(InsectRankName rankName) {
        observer().arguments("getByRankName", i -> i.identifier(rankName, "rankName"))
                .throwWhenInvalid();
        return mapper.selectByRank(rankName.rank().name(), rankName.value()).stream()
                .map(InsectFeatureAssignmentDbo::toEntity).toList();
    }

    @Override
    public List<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>>
    getByRankNames(Set<InsectRankName> rankNames) {
        observer().arguments("getByRankNames", i -> i.observableCollection(rankNames, "rankNames"))
                .throwWhenInvalid();
        if (rankNames.isEmpty()) return List.of();
        List<InsectRankKey> keys = rankNames.stream()
                .map(r -> new InsectRankKey(r.rank().name(), r.value()))
                .toList();
        return mapper.selectByRankKeys(keys).stream()
                .map(InsectFeatureAssignmentDbo::toEntity).toList();
    }

    @Override
    public List<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>>
    getByFeatureId(InsectFeatureId featureId) {
        observer().arguments("getByFeatureId", i -> i.entityId(featureId, "featureId"))
                .throwWhenInvalid();
        return mapper.selectByFeatureId(NamedValues.value(featureId).toString()).stream()
                .map(InsectFeatureAssignmentDbo::toEntity).toList();
    }
}
