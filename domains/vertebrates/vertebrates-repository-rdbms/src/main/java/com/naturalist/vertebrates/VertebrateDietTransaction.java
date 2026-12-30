package com.naturalist.vertebrates;

import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.RdbmsExceptions;
import jakarta.transaction.Transactional;

/**
 * The multi-statement writes of {@link VertebrateDietEntityRepositoryRdbms}, each run as one transaction: the row and its foods
 * commit or roll back together. A separate bean, and nothing here final, for the reason
 * {@link VertebrateFamilyTransaction} gives.
 */
@DomainService
class VertebrateDietTransaction {

    private static final Observer observer = Observer.forClass(VertebrateDietTransaction.class);

    private final VertebrateDietMapper mapper;

    VertebrateDietTransaction(VertebrateDietMapper mapper) {
        this.mapper = mapper;
    }

    /** The row, then its foods. */
    @Transactional
    void insert(VertebrateDiet entity) {
        MethodObserver methodObserver = observer.forMethod("insert");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        VertebrateDietDbo row = VertebrateDietDbo.from(entity);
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
        insertValues(entity);
    }

    /** The row, then its foods replaced wholesale. */
    @Transactional
    void update(VertebrateDiet entity) {
        MethodObserver methodObserver = observer.forMethod("update");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        Integer updated = mapper.updateById(VertebrateDietDbo.from(entity));
        methodObserver
                .state(i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
        mapper.deleteValues(NamedValues.value(entity.id()).toString());
        insertValues(entity);
    }

    /** The existence check and the write it chooses, in one transaction. */
    @Transactional
    void save(VertebrateDiet entity) {
        observer.arguments("save", i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) update(entity);
        else insert(entity);
    }

    private void insertValues(VertebrateDiet entity) {
        for (VertebrateFood value : entity.foods()) {
            mapper.insertValue(VertebrateDietFoodDbo.from(entity.id(), value));
        }
    }
}
