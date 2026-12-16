package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.ForeignKeyConstraintException;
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
 * The multi-statement writes of {@link EcologySightingPhotoEntityRepositoryRdbms}, each run as one transaction:
 * the photo row and the rows of the subjects it shows commit or roll back together, and a photo's subject rows
 * go before the photo row (the key has no cascade).
 *
 * <p>A separate bean, not annotations on the adapter: the adapter's write entry points are the {@code final}
 * {@code insert} / {@code update} / {@code save} of {@link com.naturalist.data.AbstractEntityRepository}, which
 * CGLIB cannot override, and their calls to {@code doInsert} et al. are self-invocations no proxy sees. Nothing
 * here is {@code final}, for the same reason. Inside a caller's transaction these join it. Constructed by hand
 * (the ITs and the seeder) no proxy exists and the caller's own {@code SqlSession} is the transaction.
 */
@DomainService
class EcologySightingPhotoTransaction {

    private static final Observer observer = Observer.forClass(EcologySightingPhotoTransaction.class);

    private final EcologySightingPhotoMapper mapper;
    private final ParticipantRefCodec codec;

    EcologySightingPhotoTransaction(EcologySightingPhotoMapper mapper, ParticipantRefCodec codec) {
        Objects.requireNonNull(mapper, "mapper");
        Objects.requireNonNull(codec, "codec");
        this.mapper = mapper;
        this.codec = codec;
    }

    /** The photo row, then a row for every subject it shows. */
    @Transactional
    void insert(SightingPhoto entity) {
        MethodObserver methodObserver = observer.forMethod("insert");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        EcologySightingPhotoDbo dbo = EcologySightingPhotoDbo.from(entity, codec);   // validates + throws
        requireSighting(entity, dbo);
        try {
            mapper.insert(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e)) {
                methodObserver.noticeError("sqlInsertPhoto", e, Handling.WRAPPED);
                throw new PrimaryKeyConstraintException(entity);
            }
            methodObserver.noticeError("sqlInsertPhoto", e, Handling.RETHROWN);
            throw e;
        }
        insertSubjects(methodObserver, entity);
    }

    /** The photo row, then its subject rows replaced wholesale. */
    @Transactional
    void update(SightingPhoto entity) {
        MethodObserver methodObserver = observer.forMethod("update");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        EcologySightingPhotoDbo dbo = EcologySightingPhotoDbo.from(entity, codec);
        requireSighting(entity, dbo);
        Integer updated = mapper.updateById(dbo);
        methodObserver
                .state(i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
        mapper.deleteSubjects(dbo.id);
        insertSubjects(methodObserver, entity);
    }

    /** The existence check and the write it chooses, in one transaction. */
    @Transactional
    void save(SightingPhoto entity) {
        observer.arguments("save", i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) update(entity);
        else insert(entity);
    }

    /** The photo's subject rows, then the photo row. */
    @Transactional
    void delete(String photoId) {
        observer.arguments("delete", i -> i.notBlank(photoId, "photoId")).throwWhenInvalid();
        mapper.deleteSubjects(photoId);
        mapper.deleteById(photoId);
    }

    /** Every subject row of the sighting's photos, then those photo rows. */
    @Transactional
    void deleteBySighting(String sightingId) {
        observer.arguments("deleteBySighting", i -> i.notBlank(sightingId, "sightingId")).throwWhenInvalid();
        mapper.deleteSubjectsBySighting(sightingId);
        mapper.deleteBySighting(sightingId);
    }

    /**
     * A write names the sighting only after it has been seen to exist, so a photo of an unknown sighting is
     * refused as a {@link ForeignKeyConstraintException} before any statement could fail and poison the
     * transaction; the database's own key backs it.
     */
    private void requireSighting(SightingPhoto entity, EcologySightingPhotoDbo dbo) {
        Integer sightings = mapper.countSighting(dbo.sightingId);
        SightingId sighting = entity.sightingId();
        observer.state("requireSighting", i -> i.atLeast(sightings, 1, "sightingExists"))
                .throwWhenInvalid(() -> new ForeignKeyConstraintException(entity, "sightingId", sighting));
    }

    private void insertSubjects(MethodObserver methodObserver, SightingPhoto entity) {
        String id = NamedValues.value(entity.id()).toString();
        List<EntityRef> shows = entity.shows();
        for (int i = 0; i < shows.size(); i++) {
            EcologySightingPhotoSubjectDbo subject = EcologySightingPhotoSubjectDbo.from(id, i, shows.get(i), codec);
            try {
                mapper.insertSubject(subject);
            } catch (RuntimeException e) {
                methodObserver.noticeError("sqlInsertSubject", e, Handling.RETHROWN);
                throw e;
            }
        }
    }
}
