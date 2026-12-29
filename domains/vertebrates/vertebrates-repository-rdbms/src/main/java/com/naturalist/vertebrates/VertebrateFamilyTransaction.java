package com.naturalist.vertebrates;

import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.RdbmsExceptions;
import jakarta.transaction.Transactional;

/**
 * The multi-statement writes of {@link VertebrateFamilyEntityRepositoryRdbms}, each run as one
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
class VertebrateFamilyTransaction {

    private static final Observer observer = Observer.forClass(VertebrateFamilyTransaction.class);

    private final VertebrateFamilyMapper mapper;

    VertebrateFamilyTransaction(VertebrateFamilyMapper mapper) {
        this.mapper = mapper;
    }

    /** The parent row, then every child row. */
    @Transactional
    void insert(VertebrateFamily entity) {
        MethodObserver methodObserver = observer.forMethod("insert");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        VertebrateFamilyDbo dbo = VertebrateFamilyDbo.from(entity);   // validates the parent scalars + throws
        Integer inserted;
        try {
            inserted = mapper.insert(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new PrimaryKeyConstraintException(entity, e);
            }
            methodObserver.noticeError("sqlInsert", e, Handling.RETHROWN);
            throw e;
        }
        // No row inserted: the referenced order is absent.
        methodObserver
                .state(i -> i.atLeast(inserted, 1, "orderExists"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
        insertChildren(entity);
    }

    /** The parent row, then its child rows replaced wholesale. */
    @Transactional
    void update(VertebrateFamily entity) {
        MethodObserver methodObserver = observer.forMethod("update");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        VertebrateFamilyDbo dbo = VertebrateFamilyDbo.from(entity);
        Integer updated = mapper.updateByName(dbo);
        methodObserver
                .state(i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
        mapper.deleteCommonNames(NamedValues.value(entity.name()));
        insertChildren(entity);
    }

    /** The existence check and the write it chooses, in one transaction. */
    @Transactional
    void save(VertebrateFamily entity) {
        observer.arguments("save", i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        if (mapper.selectByName(NamedValues.value(entity.name())) != null) update(entity);
        else insert(entity);
    }

    private void insertChildren(VertebrateFamily f) {
        VertebrateFamilyName name = f.name();
        for (CommonName commonName : f.commonNames()) {
            mapper.insertCommonName(VertebrateFamilyCommonNameDbo.from(name, commonName));
        }
    }
}
