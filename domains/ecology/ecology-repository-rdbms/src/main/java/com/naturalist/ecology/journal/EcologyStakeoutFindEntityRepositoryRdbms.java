package com.naturalist.ecology.journal;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.StakeoutFindId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.persistence.RdbmsExceptions;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * RDBMS adapter for {@link StakeoutFind}s — a surrogate-UUID entity with no owned children and a within-ecology key to
 * its stakeout. A write names the stakeout only after the adapter has seen it exist, so a find of an unknown stakeout
 * is refused as a {@link ForeignKeyConstraintException} before any statement could fail and poison the surrounding
 * transaction; the database's own key backs it. The subject is stored flat and rebuilt through the
 * {@link ParticipantRefCodec}.
 */
@DomainService
class EcologyStakeoutFindEntityRepositoryRdbms
        extends AbstractEntityRepository<StakeoutFindId, StakeoutFind>
        implements JournalRepository.StakeoutFindRepository {

    private final EcologyStakeoutFindMapper mapper;
    private final ParticipantRefCodec codec;

    EcologyStakeoutFindEntityRepositoryRdbms(EcologyStakeoutFindMapper mapper, ParticipantRefCodec codec) {
        Objects.requireNonNull(mapper, "mapper");
        Objects.requireNonNull(codec, "codec");
        this.mapper = mapper;
        this.codec = codec;
    }

    @Override
    protected Optional<StakeoutFind> doGetByName(StakeoutFindId id) {
        return Optional.ofNullable(mapper.selectById(NamedValues.value(id).toString())).map(dbo -> dbo.toEntity(codec));
    }

    @Override
    protected List<StakeoutFind> doGetByNameSet(Set<StakeoutFindId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return mapper.selectByIdSet(ids).stream().map(dbo -> dbo.toEntity(codec)).toList();
    }

    @Override
    protected Page<StakeoutFind> doGetPage(PageRequest request) {
        return EcologyPages.page(request, mapper::selectPage, mapper::countInWindow,
                rows -> rows.stream().map(dbo -> dbo.toEntity(codec)).toList());
    }

    @Override
    protected void doInsert(StakeoutFind entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        EcologyStakeoutFindDbo dbo = EcologyStakeoutFindDbo.from(entity, codec);   // validates + throws
        requireStakeout(entity, dbo);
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
    protected void doUpdate(StakeoutFind entity) {
        EcologyStakeoutFindDbo dbo = EcologyStakeoutFindDbo.from(entity, codec);
        requireStakeout(entity, dbo);
        Integer updated = mapper.updateById(dbo);
        observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected StakeoutFind doSave(StakeoutFind entity) {
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }

    @Override
    public List<StakeoutFind> getByStakeouts(Set<StakeoutId> stakeouts) {
        observer().arguments("getByStakeouts", i -> i
                .identifierSet(stakeouts, "stakeouts"))
                .throwWhenInvalid();
        if (stakeouts.isEmpty()) return List.of();
        List<String> ids = stakeouts.stream().map(id -> NamedValues.value(id).toString()).toList();
        return mapper.selectByStakeouts(ids).stream().map(dbo -> dbo.toEntity(codec)).toList();
    }

    @Override
    public void deleteByStakeout(StakeoutId stakeout) {
        observer().arguments("deleteByStakeout", i -> i
                .entityId(stakeout, "stakeout"))
                .throwWhenInvalid();
        mapper.deleteByStakeout(NamedValues.value(stakeout).toString());
    }

    private void requireStakeout(StakeoutFind entity, EcologyStakeoutFindDbo dbo) {
        Integer stakeouts = mapper.countStakeout(dbo.stakeoutId);
        observer()
                .state("requireStakeout", i -> i.atLeast(stakeouts, 1, "stakeoutExists"))
                .throwWhenInvalid(() -> new ForeignKeyConstraintException(entity, "stakeoutId", entity.stakeoutId()));
    }
}
