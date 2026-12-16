package com.naturalist.arachnids;

import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.Identification;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.persistence.RdbmsExceptions;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * The multi-statement writes of {@link ArachnidObservationEntityRepositoryRdbms}, each run as one
 * transaction: the parent row and its child rows commit or roll back together, so a failed child
 * insert leaves no partial row behind and a failed update does not leave the children it deleted
 * gone.
 *
 * <p>A separate bean, not annotations on the adapter: the adapter's write entry points are the
 * {@code final} {@code insert} / {@code update} / {@code save} of
 * {@link com.naturalist.data.AbstractEntityRepository}, which CGLIB cannot override, and their
 * calls to {@code doInsert} et al. are self-invocations no proxy sees. Nothing here is
 * {@code final}, for the same reason. Inside a caller's transaction these join it. Constructed
 * by hand (the ITs and the seeder) no proxy exists and the caller's own {@code SqlSession} is
 * the transaction.
 */
@DomainService
class ArachnidObservationTransaction {

    private static final Observer observer = Observer.forClass(ArachnidObservationTransaction.class);

    private final ArachnidObservationMapper mapper;

    ArachnidObservationTransaction(ArachnidObservationMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    /** The parent row, then every child row. */
    @Transactional
    void insert(OrganismObservation<ArachnidObservationId, ArachnidRankName> entity) {
        MethodObserver methodObserver = observer.forMethod("insert");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        ArachnidObservationDbo dbo = ArachnidObservationDbo.from(entity);   // validates + throws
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
        insertCandidates(entity);
    }

    /** The parent row, then its child rows replaced wholesale. */
    @Transactional
    void update(OrganismObservation<ArachnidObservationId, ArachnidRankName> entity) {
        MethodObserver methodObserver = observer.forMethod("update");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        ArachnidObservationDbo dbo = ArachnidObservationDbo.from(entity);
        Integer updated = mapper.updateById(dbo);
        methodObserver
                .state(i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
        mapper.deleteCandidates(NamedValues.value(entity.id()).toString());
        insertCandidates(entity);
    }

    /** The existence check and the write it chooses, in one transaction. */
    @Transactional
    void save(OrganismObservation<ArachnidObservationId, ArachnidRankName> entity) {
        observer.arguments("save", i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) update(entity);
        else insert(entity);
    }

    /** The child rows, then the parent rows, each in one statement; an id no row has removes nothing. */
    @Transactional
    void deleteAll(List<String> ids) {
        observer.arguments("deleteAll", i -> i.notNull(ids, "ids")).throwWhenInvalid();
        if (ids.isEmpty()) return;
        mapper.deleteCandidatesByIdSet(ids);
        mapper.deleteByIdSet(ids);
    }

    private void insertCandidates(OrganismObservation<ArachnidObservationId, ArachnidRankName> entity) {
        Identification identification = entity.identification();
        if (identification == null) return;
        String id = NamedValues.value(entity.id()).toString();
        List<Identification.Candidate> alternatives = identification.alternatives();
        for (int i = 0; i < alternatives.size(); i++) {
            mapper.insertCandidate(ArachnidObservationCandidateDbo.from(id, i, alternatives.get(i)));
        }
    }
}
