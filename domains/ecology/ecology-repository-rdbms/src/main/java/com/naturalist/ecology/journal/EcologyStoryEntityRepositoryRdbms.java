package com.naturalist.ecology.journal;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.StakeoutId;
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
 * RDBMS adapter for {@link Story}s — a surrogate-UUID entity whose linked sightings and stakeouts are two child
 * tables. Every read assembles its story rows plus one batched select per link table, keyed on the id set, so a
 * page costs three selects.
 */
@DomainService
class EcologyStoryEntityRepositoryRdbms
        extends AbstractEntityRepository<StoryId, Story>
        implements JournalRepository.StoryRepository {

    private final EcologyStoryMapper mapper;
    private final EcologyStoryTransaction transaction;

    EcologyStoryEntityRepositoryRdbms(EcologyStoryMapper mapper, EcologyStoryTransaction transaction) {
        Objects.requireNonNull(mapper, "mapper");
        Objects.requireNonNull(transaction, "transaction");
        this.mapper = mapper;
        this.transaction = transaction;
    }

    @Override
    protected Optional<Story> doGetByName(StoryId id) {
        EcologyStoryDbo dbo = mapper.selectById(NamedValues.value(id).toString());
        if (dbo == null) return Optional.empty();
        return Optional.of(assemble(List.of(dbo)).get(0));
    }

    @Override
    protected List<Story> doGetByNameSet(Set<StoryId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return assemble(mapper.selectByIdSet(ids));
    }

    @Override
    protected Page<Story> doGetPage(PageRequest request) {
        return EcologyPages.page(request, mapper::selectPage, mapper::countInWindow, this::assemble);
    }

    @Override
    protected void doInsert(Story entity) {
        transaction.insert(entity);
    }

    @Override
    protected void doUpdate(Story entity) {
        transaction.update(entity);
    }

    @Override
    protected Story doSave(Story entity) {
        transaction.save(entity);
        return entity;
    }

    @Override
    public List<Story> getByNaturalistOlderThan(NaturalistName writtenBy, @Nullable JournalCursor cursor, Integer limit) {
        observer().arguments("getByNaturalistOlderThan", i -> i
                .identifier(writtenBy, "writtenBy")
                .valueObjectOrNull(cursor, "cursor")
                .atLeast(limit, 1, "limit")
                .atMost(limit, 100, "limit"))
                .throwWhenInvalid();
        return assemble(mapper.selectByNaturalistOlderThan(NamedValues.value(writtenBy),
                cursor == null ? null : cursor.at(), cursor == null ? null : cursor.tieBreak().toString(), limit));
    }

    @Override
    public Page<Story> getByNaturalist(NaturalistName writtenBy, PageRequest request) {
        observer().arguments("getByNaturalist", i -> i
                .identifier(writtenBy, "writtenBy")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        String author = NamedValues.value(writtenBy);
        return EcologyPages.page(request,
                (limit, offset) -> mapper.selectByNaturalistPage(author, limit, offset),
                (skip, window) -> mapper.countByNaturalistInWindow(author, skip, window),
                this::assemble);
    }

    @Override
    public List<Story> getBySighting(SightingId sighting) {
        observer().arguments("getBySighting", i -> i
                .entityId(sighting, "sighting"))
                .throwWhenInvalid();
        return assemble(mapper.selectBySighting(NamedValues.value(sighting).toString()));
    }

    @Override
    public List<Story> getByStakeout(StakeoutId stakeout) {
        observer().arguments("getByStakeout", i -> i
                .entityId(stakeout, "stakeout"))
                .throwWhenInvalid();
        return assemble(mapper.selectByStakeout(NamedValues.value(stakeout).toString()));
    }

    @Override
    public void delete(StoryId id) {
        observer().arguments("delete", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        transaction.delete(id);
    }

    /** Assemble stories from the story rows plus one batched load per link table, ordered by ordinal. */
    private List<Story> assemble(List<EcologyStoryDbo> parents) {
        if (parents.isEmpty()) return List.of();
        Set<String> ids = parents.stream().map(p -> p.id).collect(Collectors.toSet());
        Map<String, List<SightingId>> sightings = mapper.selectSightings(ids).stream()
                .collect(Collectors.groupingBy(l -> l.storyId,
                        Collectors.mapping(EcologyStorySightingDbo::toSightingId, Collectors.toList())));
        Map<String, List<StakeoutId>> stakeouts = mapper.selectStakeouts(ids).stream()
                .collect(Collectors.groupingBy(l -> l.storyId,
                        Collectors.mapping(EcologyStoryStakeoutDbo::toStakeoutId, Collectors.toList())));
        return parents.stream()
                .map(p -> p.toEntity(sightings.getOrDefault(p.id, List.of()), stakeouts.getOrDefault(p.id, List.of())))
                .toList();
    }
}
