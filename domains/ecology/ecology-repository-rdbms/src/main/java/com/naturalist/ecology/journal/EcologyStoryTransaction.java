package com.naturalist.ecology.journal;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.RdbmsExceptions;
import jakarta.transaction.Transactional;

import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The multi-statement writes of {@link EcologyStoryEntityRepositoryRdbms}, each run as one transaction: the story
 * row and its link rows commit or roll back together. A separate bean for the reason
 * {@link EcologySightingTransaction} gives.
 */
@DomainService
class EcologyStoryTransaction {

    private static final Observer observer = Observer.forClass(EcologyStoryTransaction.class);

    private final EcologyStoryMapper mapper;

    EcologyStoryTransaction(EcologyStoryMapper mapper) {
        this.mapper = mapper;
    }

    /** The story row, then every link row. */
    @Transactional
    void insert(Story entity) {
        MethodObserver methodObserver = observer.forMethod("insert");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        EcologyStoryDbo dbo = EcologyStoryDbo.from(entity);   // validates + throws
        requireLinksExist(entity);
        try {
            mapper.insert(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new PrimaryKeyConstraintException(entity, e);
            }
            methodObserver.noticeError("sqlInsert", e, Handling.RETHROWN);
            throw e;
        }
        insertLinks(entity);
    }

    /** The story row, then its link rows replaced wholesale. */
    @Transactional
    void update(Story entity) {
        MethodObserver methodObserver = observer.forMethod("update");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        EcologyStoryDbo dbo = EcologyStoryDbo.from(entity);
        requireLinksExist(entity);
        Integer updated = mapper.updateById(dbo);
        methodObserver
                .state(i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
        mapper.deleteSightings(dbo.id);
        mapper.deleteStakeouts(dbo.id);
        insertLinks(entity);
    }

    /** The existence check and the write it chooses, in one transaction. */
    @Transactional
    void save(Story entity) {
        observer.arguments("save", i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) update(entity);
        else insert(entity);
    }

    /** Removes the story; its link rows go with it. */
    @Transactional
    void delete(StoryId id) {
        observer.arguments("delete", i -> i.entityId(id, "id")).throwWhenInvalid();
        mapper.deleteById(NamedValues.value(id).toString());
    }

    /**
     * A story's links are hard references: one to a sighting or stakeout that does not exist is refused as a
     * {@link ForeignKeyConstraintException}. Each kind is checked in one select keyed on the id set, before any
     * statement could fail and abort the surrounding transaction; the database's keys back it.
     */
    private void requireLinksExist(Story entity) {
        Set<String> sightings = new HashSet<>();
        entity.sightings().forEach(sighting -> sightings.add(NamedValues.value(sighting).toString()));
        if (!sightings.isEmpty()) {
            Set<String> known = new HashSet<>(mapper.selectExistingSightingIds(sightings));
            for (SightingId sighting : entity.sightings()) {
                observer.state("requireLinksExist",
                        i -> i.isTrue(known.contains(NamedValues.value(sighting).toString()), "sightingExists"))
                        .throwWhenInvalid(() -> new ForeignKeyConstraintException(entity, "sightings", sighting));
            }
        }
        Set<String> stakeouts = new HashSet<>();
        entity.stakeouts().forEach(stakeout -> stakeouts.add(NamedValues.value(stakeout).toString()));
        if (!stakeouts.isEmpty()) {
            Set<String> known = new HashSet<>(mapper.selectExistingStakeoutIds(stakeouts));
            for (StakeoutId stakeout : entity.stakeouts()) {
                observer.state("requireLinksExist",
                        i -> i.isTrue(known.contains(NamedValues.value(stakeout).toString()), "stakeoutExists"))
                        .throwWhenInvalid(() -> new ForeignKeyConstraintException(entity, "stakeouts", stakeout));
            }
        }
    }

    private void insertLinks(Story entity) {
        MethodObserver methodObserver = observer.forMethod("insertLinks");
        String id = NamedValues.value(entity.id()).toString();
        List<SightingId> sightings = entity.sightings();
        for (int i = 0; i < sightings.size(); i++) {
            EcologyStorySightingDbo link = EcologyStorySightingDbo.from(id, i, sightings.get(i));
            SightingId sighting = sightings.get(i);
            try {
                mapper.insertSighting(link);
            } catch (RuntimeException e) {
                if (isForeignKeyViolation(e)) {
                    // the linked entry went between the check and the write: answered as the check would have
                    methodObserver.noticeError("sqlInsertSighting", e, Handling.WRAPPED);
                    throw new ForeignKeyConstraintException(entity, "sightings", sighting, e);
                }
                methodObserver.noticeError("sqlInsertSighting", e, Handling.RETHROWN);
                throw e;
            }
        }
        List<StakeoutId> stakeouts = entity.stakeouts();
        for (int i = 0; i < stakeouts.size(); i++) {
            EcologyStoryStakeoutDbo link = EcologyStoryStakeoutDbo.from(id, i, stakeouts.get(i));
            StakeoutId stakeout = stakeouts.get(i);
            try {
                mapper.insertStakeout(link);
            } catch (RuntimeException e) {
                if (isForeignKeyViolation(e)) {
                    // the linked entry went between the check and the write: answered as the check would have
                    methodObserver.noticeError("sqlInsertStakeout", e, Handling.WRAPPED);
                    throw new ForeignKeyConstraintException(entity, "stakeouts", stakeout, e);
                }
                methodObserver.noticeError("sqlInsertStakeout", e, Handling.RETHROWN);
                throw e;
            }
        }
    }

    /** True if {@code t}'s cause chain carries SQLState {@code 23503} (foreign key violation). */
    private static boolean isForeignKeyViolation(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof SQLException sql && "23503".equals(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }
}
