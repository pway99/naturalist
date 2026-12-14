package com.naturalist.ecology.log;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.WatchId;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.RdbmsExceptions;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * The multi-statement writes of {@link EcologyWatchEntityRepositoryRdbms}, each run as one transaction: the
 * watch row and its found rows commit or roll back together. A separate bean for the reason
 * {@link EcologySightingTransaction} gives.
 */
@DomainService
class EcologyWatchTransaction {

    private static final Observer observer = Observer.forClass(EcologyWatchTransaction.class);

    private final EcologyWatchMapper mapper;
    private final ParticipantRefCodec codec;

    EcologyWatchTransaction(EcologyWatchMapper mapper, ParticipantRefCodec codec) {
        Objects.requireNonNull(mapper, "mapper");
        Objects.requireNonNull(codec, "codec");
        this.mapper = mapper;
        this.codec = codec;
    }

    /** The watch row, then every found row. */
    @Transactional
    void insert(Watch entity) {
        MethodObserver methodObserver = observer.forMethod("insert");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        EcologyWatchDbo dbo = EcologyWatchDbo.from(entity, codec);   // validates + throws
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
        insertFound(entity);
    }

    /** The watch row, then its found rows replaced wholesale. */
    @Transactional
    void update(Watch entity) {
        MethodObserver methodObserver = observer.forMethod("update");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        EcologyWatchDbo dbo = EcologyWatchDbo.from(entity, codec);
        Integer updated = mapper.updateById(dbo);
        methodObserver
                .state(i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
        mapper.deleteFound(dbo.id);
        insertFound(entity);
    }

    /** The existence check and the write it chooses, in one transaction. */
    @Transactional
    void save(Watch entity) {
        observer.arguments("save", i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) update(entity);
        else insert(entity);
    }

    /** Removes the watch; its found rows go with it. */
    @Transactional
    void delete(WatchId id) {
        observer.arguments("delete", i -> i.entityId(id, "id")).throwWhenInvalid();
        mapper.deleteById(NamedValues.value(id).toString());
    }

    private void insertFound(Watch entity) {
        String id = NamedValues.value(entity.id()).toString();
        List<Watch.Found> found = entity.found();
        for (int i = 0; i < found.size(); i++) {
            mapper.insertFound(EcologyWatchFoundDbo.from(id, i, found.get(i), codec));
        }
    }
}
