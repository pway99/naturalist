package com.naturalist.ecology.journal;

import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.Identification;
import com.naturalist.persistence.RdbmsExceptions;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * The multi-statement writes of {@link EcologySightingEntityRepositoryRdbms}, each run as one transaction: the
 * parent row and its child rows commit or roll back together, so a failed child insert leaves no partial row
 * behind and a failed update does not leave the children it deleted gone.
 *
 * <p>A separate bean, not annotations on the adapter: the adapter's write entry points are the {@code final}
 * {@code insert} / {@code update} / {@code save} of {@link com.naturalist.data.AbstractEntityRepository}, which
 * CGLIB cannot override, and their calls to {@code doInsert} et al. are self-invocations no proxy sees. Nothing
 * here is {@code final}, for the same reason. Inside a caller's transaction these join it. Constructed by hand
 * (the ITs and the seeder) no proxy exists and the caller's own {@code SqlSession} is the transaction.
 */
@DomainService
class EcologySightingTransaction {

    private static final Observer observer = Observer.forClass(EcologySightingTransaction.class);

    private final EcologySightingMapper mapper;
    private final ParticipantRefCodec codec;

    EcologySightingTransaction(EcologySightingMapper mapper, ParticipantRefCodec codec) {
        Objects.requireNonNull(mapper, "mapper");
        Objects.requireNonNull(codec, "codec");
        this.mapper = mapper;
        this.codec = codec;
    }

    /** The parent row, then every child row. */
    @Transactional
    void insert(Sighting entity) {
        MethodObserver methodObserver = observer.forMethod("insert");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        EcologySightingDbo dbo = EcologySightingDbo.from(entity);   // validates + throws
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
        insertChildren(entity);
    }

    /** The parent row, then its child rows replaced wholesale. */
    @Transactional
    void update(Sighting entity) {
        MethodObserver methodObserver = observer.forMethod("update");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        EcologySightingDbo dbo = EcologySightingDbo.from(entity);
        Integer updated = mapper.updateById(dbo);
        methodObserver
                .state(i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
        String id = dbo.id;
        mapper.deleteParticipants(id);
        mapper.deleteInteractions(id);
        mapper.deleteCandidates(id);
        insertChildren(entity);
    }

    /** The existence check and the write it chooses, in one transaction. */
    @Transactional
    void save(Sighting entity) {
        observer.arguments("save", i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) update(entity);
        else insert(entity);
    }

    /**
     * Removes the sighting, its children going with it, unless a photo still belongs to it: the photo count and
     * the delete are one transaction, and the refusal is raised before any statement could fail, so the
     * transaction stays usable. The database's own key backs it.
     */
    @Transactional
    void delete(Sighting entity) {
        MethodObserver methodObserver = observer.forMethod("delete");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        String id = NamedValues.value(entity.id()).toString();
        Integer photos = mapper.countPhotos(id);
        methodObserver.state(i -> i.atMost(photos, 0, "noPhotos"))
                .throwWhenInvalid(() -> new ForeignKeyConstraintException(entity, "photos", photos));
        mapper.deleteById(id);
    }

    private void insertChildren(Sighting entity) {
        String id = NamedValues.value(entity.id()).toString();
        List<Participant> participants = entity.participants();
        for (int i = 0; i < participants.size(); i++) {
            mapper.insertParticipant(EcologySightingParticipantDbo.from(id, i, participants.get(i), codec));
        }
        List<Interaction> interactions = entity.interactions();
        for (int i = 0; i < interactions.size(); i++) {
            mapper.insertInteraction(EcologySightingInteractionDbo.from(id, i, interactions.get(i), codec));
        }
        Identification identification = entity.identification();
        if (identification == null) return;
        List<Identification.Candidate> alternatives = identification.alternatives();
        for (int i = 0; i < alternatives.size(); i++) {
            mapper.insertCandidate(EcologySightingCandidateDbo.from(id, i, alternatives.get(i)));
        }
    }
}
