package com.naturalist.ecology.journal;

import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.ecology.journal.JournalEntityCollections.StoryCollection;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Thin adapter for {@link JournalQuery.StoryQuery}: observe, dispatch, delegate (ADR-010).
 */
@DomainService
class EcologyStoryQueryImpl
        extends AbstractEntityQuery<StoryId, Story, StoryCollection, JournalRepository.StoryRepository>
        implements JournalQuery.StoryQuery {

    EcologyStoryQueryImpl(JournalRepository.StoryRepository repository) {
        super(repository);
    }

    @Override
    public StoryCollection findByNameSet(Set<StoryId> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return StoryCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public Optional<Story> forNaturalistAndId(NaturalistName writtenBy, StoryId id) {
        MethodObserver methodObserver = observer().forMethod("forNaturalistAndId");
        methodObserver.arguments(i -> i
                .identifier(writtenBy, "writtenBy")
                .entityId(id, "id"))
                .throwWhenInvalid();
        Optional<Story> found = repository().getByName(id);
        // a missing entry and another naturalist's answer alike, each counted under its own name
        return methodObserver.state(s -> s
                .isPresent(found, "entryFound")
                .when(found.isPresent(), c -> c
                        .isTrue(writtenBy.equals(found.get().writtenBy()), "ownedByViewer")))
                .observe(Level.INFO)
                .whenValid(() -> found)
                .otherwise(Optional::empty);
    }

    @Override
    public List<Story> olderThan(NaturalistName writtenBy, @Nullable JournalCursor cursor, Integer limit) {
        observer().arguments("olderThan", i -> i
                .identifier(writtenBy, "writtenBy")
                .valueObjectOrNull(cursor, "cursor")
                .atLeast(limit, 1, "limit")
                .atMost(limit, 100, "limit"))
                .throwWhenInvalid();
        return repository().getByNaturalistOlderThan(writtenBy, cursor, limit);
    }

    @Override
    public Page<Story> forNaturalist(NaturalistName writtenBy, PageRequest request) {
        observer().arguments("forNaturalist", i -> i
                .identifier(writtenBy, "writtenBy")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        return repository().getByNaturalist(writtenBy, request);
    }

    @Override
    public StoryCollection forSighting(SightingId sighting) {
        observer().arguments("forSighting", i -> i
                .entityId(sighting, "sighting"))
                .throwWhenInvalid();
        return StoryCollection.of(repository().getBySighting(sighting));
    }

    @Override
    public StoryCollection forStakeout(StakeoutId stakeout) {
        observer().arguments("forStakeout", i -> i
                .entityId(stakeout, "stakeout"))
                .throwWhenInvalid();
        return StoryCollection.of(repository().getByStakeout(stakeout));
    }
}
