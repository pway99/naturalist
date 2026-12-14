package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.persistence.RdbmsExceptions;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * RDBMS adapter for {@link StakeoutInfo}s, the roots of the stakeouts — one row each, with no owned children: the
 * finds are {@link EcologyStakeoutFindEntityRepositoryRdbms}'s. The target is stored flat and rebuilt through the
 * {@link ParticipantRefCodec}; the subject set of {@code getByNaturalistAndParticipants} resolves, against the target
 * and the stakeout's finds alike, in one query. A delete is refused while a find still belongs to the stakeout,
 * before any statement could fail and poison the surrounding transaction; the story links go with it (ON DELETE
 * CASCADE).
 */
@DomainService
class EcologyStakeoutInfoEntityRepositoryRdbms
        extends AbstractEntityRepository<StakeoutId, StakeoutInfo>
        implements JournalRepository.StakeoutInfoRepository {

    private final EcologyStakeoutInfoMapper mapper;
    private final ParticipantRefCodec codec;

    EcologyStakeoutInfoEntityRepositoryRdbms(EcologyStakeoutInfoMapper mapper, ParticipantRefCodec codec) {
        Objects.requireNonNull(mapper, "mapper");
        Objects.requireNonNull(codec, "codec");
        this.mapper = mapper;
        this.codec = codec;
    }

    @Override
    protected Optional<StakeoutInfo> doGetByName(StakeoutId id) {
        return Optional.ofNullable(mapper.selectById(NamedValues.value(id).toString())).map(dbo -> dbo.toEntity(codec));
    }

    @Override
    protected List<StakeoutInfo> doGetByNameSet(Set<StakeoutId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return entities(mapper.selectByIdSet(ids));
    }

    @Override
    protected Page<StakeoutInfo> doGetPage(PageRequest request) {
        return EcologyPages.page(request, mapper::selectPage, mapper::countInWindow, this::entities);
    }

    @Override
    protected void doInsert(StakeoutInfo entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        EcologyStakeoutInfoDbo dbo = EcologyStakeoutInfoDbo.from(entity, codec);   // validates + throws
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
    protected void doUpdate(StakeoutInfo entity) {
        EcologyStakeoutInfoDbo dbo = EcologyStakeoutInfoDbo.from(entity, codec);
        Integer updated = mapper.updateById(dbo);
        observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected StakeoutInfo doSave(StakeoutInfo entity) {
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }

    @Override
    public List<StakeoutInfo> getByNaturalistOlderThan(NaturalistName observedBy, @Nullable JournalCursor cursor,
                                                       Integer limit) {
        observer().arguments("getByNaturalistOlderThan", i -> i
                .identifier(observedBy, "observedBy")
                .valueObjectOrNull(cursor, "cursor")
                .atLeast(limit, 1, "limit")
                .atMost(limit, 100, "limit"))
                .throwWhenInvalid();
        return entities(mapper.selectByNaturalistOlderThan(NamedValues.value(observedBy),
                cursor == null ? null : cursor.at(), cursor == null ? null : cursor.tieBreak().toString(), limit));
    }

    @Override
    public Page<StakeoutInfo> getByNaturalist(NaturalistName observedBy, PageRequest request) {
        observer().arguments("getByNaturalist", i -> i
                .identifier(observedBy, "observedBy")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        String owner = NamedValues.value(observedBy);
        return EcologyPages.page(request,
                (limit, offset) -> mapper.selectByNaturalistPage(owner, limit, offset),
                (skip, window) -> mapper.countByNaturalistInWindow(owner, skip, window),
                this::entities);
    }

    @Override
    public List<StakeoutInfo> getByNaturalistAndParticipants(NaturalistName observedBy, Set<EntityRef> subjects) {
        observer().arguments("getByNaturalistAndParticipants", i -> i
                .identifier(observedBy, "observedBy")
                .valueObjectCollection(subjects, "subjects"))
                .throwWhenInvalid();
        if (subjects.isEmpty()) return List.of();
        List<EcologyRefKey> keys = subjects.stream()
                .map(subject -> new EcologyRefKey(subject.domain().value(), codec.rankOf(subject),
                        NamedValues.value(subject.name())))
                .toList();
        return entities(mapper.selectByNaturalistAndParticipants(NamedValues.value(observedBy), keys));
    }

    @Override
    public List<StakeoutInfo> getByNaturalistAndIds(NaturalistName observedBy, Set<StakeoutId> ids) {
        observer().arguments("getByNaturalistAndIds", i -> i
                .identifier(observedBy, "observedBy")
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        if (ids.isEmpty()) return List.of();
        List<String> keys = ids.stream().map(id -> NamedValues.value(id).toString()).toList();
        return entities(mapper.selectByNaturalistAndIds(NamedValues.value(observedBy), keys));
    }

    @Override
    public void delete(StakeoutId id) {
        MethodObserver methodObserver = observer().forMethod("delete");
        methodObserver.arguments(i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        Optional<StakeoutInfo> stored = getByName(id);
        if (stored.isEmpty()) return;
        String key = NamedValues.value(id).toString();
        Integer finds = mapper.countFinds(key);
        methodObserver.state(i -> i.atMost(finds, 0, "noFinds"))
                .throwWhenInvalid(() -> new ForeignKeyConstraintException(stored.get(), "finds", finds));
        mapper.deleteById(key);
    }

    private List<StakeoutInfo> entities(List<EcologyStakeoutInfoDbo> rows) {
        return rows.stream().map(dbo -> dbo.toEntity(codec)).toList();
    }
}
