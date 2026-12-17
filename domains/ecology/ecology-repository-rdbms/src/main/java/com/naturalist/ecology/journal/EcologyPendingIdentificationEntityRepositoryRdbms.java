package com.naturalist.ecology.journal;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.persistence.RdbmsExceptions;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * RDBMS adapter for {@link PendingIdentification}s: one row each, no children and no key to another table. Reads are
 * owner-scoped where the journal's are. A claim, a settle, a resubmit and a guarded delete are each one guarded {@code UPDATE} or
 * {@code DELETE}, so only one of two writers racing for the same request wins, and the affected-row count says which. The participants and interactions are stored as {@code jsonb} and rebuilt through the
 * {@link ParticipantRefCodec}.
 */
@DomainService
class EcologyPendingIdentificationEntityRepositoryRdbms
        extends AbstractEntityRepository<PendingIdentificationId, PendingIdentification>
        implements JournalRepository.PendingIdentificationRepository {

    private final EcologyPendingIdentificationMapper mapper;
    private final ParticipantRefCodec codec;

    EcologyPendingIdentificationEntityRepositoryRdbms(EcologyPendingIdentificationMapper mapper,
                                                      ParticipantRefCodec codec) {
        Objects.requireNonNull(mapper, "mapper");
        Objects.requireNonNull(codec, "codec");
        this.mapper = mapper;
        this.codec = codec;
    }

    @Override
    protected Optional<PendingIdentification> doGetByName(PendingIdentificationId id) {
        return Optional.ofNullable(mapper.selectById(NamedValues.value(id).toString())).map(dbo -> dbo.toEntity(codec));
    }

    @Override
    protected List<PendingIdentification> doGetByNameSet(Set<PendingIdentificationId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return mapper.selectByIdSet(ids).stream().map(dbo -> dbo.toEntity(codec)).toList();
    }

    @Override
    protected Page<PendingIdentification> doGetPage(PageRequest request) {
        return EcologyPages.page(request, mapper::selectPage, mapper::countInWindow, this::assemble);
    }

    @Override
    protected void doInsert(PendingIdentification entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        EcologyPendingIdentificationDbo dbo = EcologyPendingIdentificationDbo.from(entity, codec);   // validates + throws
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
    }

    @Override
    protected void doUpdate(PendingIdentification entity) {
        EcologyPendingIdentificationDbo dbo = EcologyPendingIdentificationDbo.from(entity, codec);
        Integer updated = mapper.updateById(dbo);
        observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected PendingIdentification doSave(PendingIdentification entity) {
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }

    @Override
    public Page<PendingIdentification> forNaturalist(NaturalistName naturalist, PageRequest request) {
        observer().arguments("forNaturalist", i -> i
                .identifier(naturalist, "naturalist")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        String owner = NamedValues.value(naturalist);
        return EcologyPages.page(request,
                (limit, offset) -> mapper.selectByNaturalistPage(owner, limit, offset),
                (skip, window) -> mapper.countByNaturalistInWindow(owner, skip, window),
                this::assemble);
    }

    @Override
    public Integer countWaiting(NaturalistName naturalist) {
        observer().arguments("countWaiting", i -> i
                .identifier(naturalist, "naturalist"))
                .throwWhenInvalid();
        return mapper.countWaiting(NamedValues.value(naturalist));
    }

    @Override
    public boolean claim(PendingIdentificationId id, Instant now, Instant staleBefore) {
        observer().arguments("claim", i -> i
                .entityId(id, "id")
                .notNull(now, "now")
                .notNull(staleBefore, "staleBefore"))
                .throwWhenInvalid();
        return mapper.claim(NamedValues.value(id).toString(), now, staleBefore) == 1;
    }

    @Override
    public void releaseClaim(PendingIdentificationId id) {
        observer().arguments("releaseClaim", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        mapper.releaseClaim(NamedValues.value(id).toString());
    }

    @Override
    public boolean settle(PendingIdentification settled) {
        observer().arguments("settle", i -> i
                .namedEntity(settled, "settled"))
                .throwWhenInvalid();
        return mapper.settleById(EcologyPendingIdentificationDbo.from(settled, codec)) == 1;
    }

    @Override
    public boolean deleteWaiting(PendingIdentificationId id) {
        observer().arguments("deleteWaiting", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        return mapper.deleteWaitingById(NamedValues.value(id).toString()) == 1;
    }

    @Override
    public boolean resubmit(PendingIdentification request) {
        observer().arguments("resubmit", i -> i
                .namedEntity(request, "request"))
                .throwWhenInvalid();
        return mapper.resubmitById(EcologyPendingIdentificationDbo.from(request, codec)) == 1;
    }

    @Override
    public boolean deleteSettled(PendingIdentificationId id) {
        observer().arguments("deleteSettled", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        return mapper.deleteSettledById(NamedValues.value(id).toString()) == 1;
    }

    @Override
    public Page<PendingIdentification> claimable(Instant staleBefore, PageRequest request) {
        observer().arguments("claimable", i -> i
                .notNull(staleBefore, "staleBefore")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        return EcologyPages.page(request,
                (limit, offset) -> mapper.selectClaimablePage(staleBefore, limit, offset),
                (skip, window) -> mapper.countClaimableInWindow(staleBefore, skip, window),
                this::assemble);
    }

    @Override
    public Page<PendingIdentification> settledBefore(Instant before, PageRequest request) {
        observer().arguments("settledBefore", i -> i
                .notNull(before, "before")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        return EcologyPages.page(request,
                (limit, offset) -> mapper.selectSettledBeforePage(before, limit, offset),
                (skip, window) -> mapper.countSettledBeforeInWindow(before, skip, window),
                this::assemble);
    }

    @Override
    public void delete(PendingIdentificationId id) {
        observer().arguments("delete", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        mapper.deleteById(NamedValues.value(id).toString());
    }

    private List<PendingIdentification> assemble(List<EcologyPendingIdentificationDbo> rows) {
        return rows.stream().map(dbo -> dbo.toEntity(codec)).toList();
    }
}
