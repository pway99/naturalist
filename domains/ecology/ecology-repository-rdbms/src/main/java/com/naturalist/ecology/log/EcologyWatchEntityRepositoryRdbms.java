package com.naturalist.ecology.log;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.WatchId;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RDBMS adapter for {@link Watch}es — a surrogate-UUID entity with one child table (what was found). Every read
 * assembles its watch rows plus one batched select of the found rows, keyed on the id set, so a page costs two
 * selects. The target and every visitor are stored flat and rebuilt through the {@link ParticipantRefCodec}; the
 * subject set of {@code getByNaturalistAndParticipants} resolves, against target and visitors alike, in one query.
 */
@DomainService
class EcologyWatchEntityRepositoryRdbms
        extends AbstractEntityRepository<WatchId, Watch>
        implements LogRepository.WatchRepository {

    private final EcologyWatchMapper mapper;
    private final EcologyWatchTransaction transaction;
    private final ParticipantRefCodec codec;

    EcologyWatchEntityRepositoryRdbms(EcologyWatchMapper mapper, EcologyWatchTransaction transaction,
                                      ParticipantRefCodec codec) {
        Objects.requireNonNull(mapper, "mapper");
        Objects.requireNonNull(transaction, "transaction");
        Objects.requireNonNull(codec, "codec");
        this.mapper = mapper;
        this.transaction = transaction;
        this.codec = codec;
    }

    @Override
    protected Optional<Watch> doGetByName(WatchId id) {
        EcologyWatchDbo dbo = mapper.selectById(NamedValues.value(id).toString());
        if (dbo == null) return Optional.empty();
        return Optional.of(assemble(List.of(dbo)).get(0));
    }

    @Override
    protected List<Watch> doGetByNameSet(Set<WatchId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return assemble(mapper.selectByIdSet(ids));
    }

    @Override
    protected Page<Watch> doGetPage(PageRequest request) {
        return EcologyPages.page(request, mapper::selectPage, mapper::countInWindow, this::assemble);
    }

    @Override
    protected void doInsert(Watch entity) {
        transaction.insert(entity);
    }

    @Override
    protected void doUpdate(Watch entity) {
        transaction.update(entity);
    }

    @Override
    protected Watch doSave(Watch entity) {
        transaction.save(entity);
        return entity;
    }

    @Override
    public List<Watch> getByNaturalistOlderThan(NaturalistName observedBy, @Nullable LogCursor cursor, Integer limit) {
        observer().arguments("getByNaturalistOlderThan", i -> i
                .identifier(observedBy, "observedBy")
                .valueObjectOrNull(cursor, "cursor")
                .atLeast(limit, 1, "limit")
                .atMost(limit, 100, "limit"))
                .throwWhenInvalid();
        return assemble(mapper.selectByNaturalistOlderThan(NamedValues.value(observedBy),
                cursor == null ? null : cursor.at(), cursor == null ? null : cursor.tieBreak().toString(), limit));
    }

    @Override
    public Page<Watch> getByNaturalist(NaturalistName observedBy, PageRequest request) {
        observer().arguments("getByNaturalist", i -> i
                .identifier(observedBy, "observedBy")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        String owner = NamedValues.value(observedBy);
        return EcologyPages.page(request,
                (limit, offset) -> mapper.selectByNaturalistPage(owner, limit, offset),
                (skip, window) -> mapper.countByNaturalistInWindow(owner, skip, window),
                this::assemble);
    }

    @Override
    public List<Watch> getByNaturalistAndParticipants(NaturalistName observedBy, Set<EntityRef> subjects) {
        observer().arguments("getByNaturalistAndParticipants", i -> i
                .identifier(observedBy, "observedBy")
                .valueObjectCollection(subjects, "subjects"))
                .throwWhenInvalid();
        if (subjects.isEmpty()) return List.of();
        List<EcologyRefKey> keys = subjects.stream()
                .map(subject -> new EcologyRefKey(subject.domain().value(), codec.rankOf(subject),
                        NamedValues.value(subject.name())))
                .toList();
        return assemble(mapper.selectByNaturalistAndParticipants(NamedValues.value(observedBy), keys));
    }

    @Override
    public List<Watch> getByNaturalistAndIds(NaturalistName observedBy, Set<WatchId> ids) {
        observer().arguments("getByNaturalistAndIds", i -> i
                .identifier(observedBy, "observedBy")
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        if (ids.isEmpty()) return List.of();
        List<String> keys = ids.stream().map(id -> NamedValues.value(id).toString()).toList();
        return assemble(mapper.selectByNaturalistAndIds(NamedValues.value(observedBy), keys));
    }

    @Override
    public void delete(WatchId id) {
        observer().arguments("delete", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        transaction.delete(id);
    }

    /** Assemble watches from the watch rows plus one batched load of the found rows, ordered by ordinal. */
    private List<Watch> assemble(List<EcologyWatchDbo> parents) {
        if (parents.isEmpty()) return List.of();
        Set<String> ids = parents.stream().map(p -> p.id).collect(Collectors.toSet());
        Map<String, List<Watch.Found>> found = mapper.selectFound(ids).stream()
                .collect(Collectors.groupingBy(f -> f.watchId,
                        Collectors.mapping(f -> f.toFound(codec), Collectors.toList())));
        return parents.stream()
                .map(p -> p.toEntity(found.getOrDefault(p.id, List.of()), codec))
                .toList();
    }
}
