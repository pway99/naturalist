package com.naturalist.clades;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.exception.UniqueConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.RdbmsExceptions;
import jakarta.transaction.Transactional;

import java.util.Objects;

/**
 * The multi-statement writes of {@link CladeInfoEntityRepositoryRdbms}, each run as one transaction: the {@code clade}
 * row and its {@code clade_lower_boundary} rows commit or roll back together.
 *
 * <p>A separate bean, not annotations on the adapter: the adapter's write entry points are the {@code final}
 * {@code insert} / {@code update} / {@code save} of {@link com.naturalist.data.AbstractEntityRepository}, which CGLIB
 * cannot override, and their calls to {@code doInsert} et al. are self-invocations no proxy sees. Nothing here is
 * {@code final}, for the same reason. Constructed by hand (the ITs) no proxy exists and the caller's own
 * {@code SqlSession} is the transaction.
 */
@DomainService
class CladeInfoTransaction {

    private static final Observer observer = Observer.forClass(CladeInfoTransaction.class);

    private final CladeInfoMapper mapper;

    CladeInfoTransaction(CladeInfoMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    /** The partial unique index holding one bookmark per EOL node (schema/clades.sql). */
    static final String BOOKMARK_INDEX = "clade_bookmark_eol_node_uq";

    /** The parent row, then every lower boundary. */
    @Transactional
    void insert(CladeInfo entity) {
        MethodObserver methodObserver = observer.forMethod("insert");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        CladeInfoDbo dbo = CladeInfoDbo.from(entity);
        try {
            mapper.insert(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e, BOOKMARK_INDEX)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new UniqueConstraintException(entity, "eolNode", entity.placement().nodes());
            }
            if (RdbmsExceptions.isUniqueViolation(e)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new PrimaryKeyConstraintException(entity);
            }
            methodObserver.noticeError("sqlInsert", e, Handling.RETHROWN);
            throw e;
        }
        insertLowerBoundaries(entity);
    }

    /** The parent row, then its lower boundaries replaced wholesale. */
    @Transactional
    void update(CladeInfo entity) {
        MethodObserver methodObserver = observer.forMethod("update");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        CladeInfoDbo dbo = CladeInfoDbo.from(entity);
        Integer updated;
        try {
            updated = mapper.updateByName(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e, BOOKMARK_INDEX)) {
                methodObserver.noticeError("sqlUpdate", e, Handling.WRAPPED);
                throw new UniqueConstraintException(entity, "eolNode", entity.placement().nodes());
            }
            methodObserver.noticeError("sqlUpdate", e, Handling.RETHROWN);
            throw e;
        }
        methodObserver
                .state(i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
        mapper.deleteLowerBoundaries(NamedValues.value(entity.name()));
        insertLowerBoundaries(entity);
    }

    /** The existence check and the write it chooses, in one transaction. */
    @Transactional
    void save(CladeInfo entity) {
        observer.arguments("save", i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        if (mapper.selectByName(NamedValues.value(entity.name())) != null) update(entity);
        else insert(entity);
    }

    private void insertLowerBoundaries(CladeInfo c) {
        if (c.placement() instanceof CladeInfo.BetweenRungs betweenRungs) {
            for (EolPageId node : betweenRungs.lower()) {
                mapper.insertLowerBoundary(CladeLowerBoundaryDbo.from(c.name(), node));
            }
        }
    }
}
