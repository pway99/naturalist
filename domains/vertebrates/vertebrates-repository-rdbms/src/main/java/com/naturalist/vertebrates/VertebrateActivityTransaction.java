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
 * The multi-statement writes of {@link VertebrateActivityEntityRepositoryRdbms}, each run as one transaction: the row and its times
 * commit or roll back together. A separate bean, and nothing here final, for the reason
 * {@link VertebrateFamilyTransaction} gives.
 */
@DomainService
class VertebrateActivityTransaction {

    private static final Observer observer = Observer.forClass(VertebrateActivityTransaction.class);

    private final VertebrateActivityMapper mapper;

    VertebrateActivityTransaction(VertebrateActivityMapper mapper) {
        this.mapper = mapper;
    }

    /** The row, then its times. */
    @Transactional
    void insert(VertebrateActivity entity) {
        MethodObserver methodObserver = observer.forMethod("insert");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        VertebrateActivityDbo row = VertebrateActivityDbo.from(entity);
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

    /** The row, then its times replaced wholesale. */
    @Transactional
    void update(VertebrateActivity entity) {
        MethodObserver methodObserver = observer.forMethod("update");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        Integer updated = mapper.updateById(VertebrateActivityDbo.from(entity));
        methodObserver
                .state(i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
        mapper.deleteValues(NamedValues.value(entity.id()).toString());
        insertValues(entity);
    }

    /** The existence check and the write it chooses, in one transaction. */
    @Transactional
    void save(VertebrateActivity entity) {
        observer.arguments("save", i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) update(entity);
        else insert(entity);
    }

    private void insertValues(VertebrateActivity entity) {
        for (ActivityTime value : entity.times()) {
            mapper.insertValue(VertebrateActivityTimeDbo.from(entity.id(), value));
        }
    }
}
