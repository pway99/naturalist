package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.ecology.journal.JournalEntityCollections.StakeoutCollection;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Thin adapter for {@link JournalQuery.StakeoutQuery}: observe, dispatch, delegate (ADR-010). Each read takes the roots
 * from the info repository and hands them to the {@link EcologyStakeoutFactory}, which adds their finds in one read.
 */
@DomainService
class EcologyStakeoutQueryImpl implements JournalQuery.StakeoutQuery {

    private static final Observer observer = Observer.forClass(EcologyStakeoutQueryImpl.class);
    private final JournalRepository.StakeoutInfoRepository infos;
    private final EcologyStakeoutFactory factory;

    EcologyStakeoutQueryImpl(JournalRepository.StakeoutInfoRepository infos, EcologyStakeoutFactory factory) {
        this.infos = Objects.requireNonNull(infos, "infos");
        this.factory = Objects.requireNonNull(factory, "factory");
    }

    @Override
    public Optional<Stakeout> forNaturalistAndId(NaturalistName observedBy, StakeoutId id) {
        MethodObserver methodObserver = observer.forMethod("forNaturalistAndId");
        methodObserver.arguments(i -> i
                .identifier(observedBy, "observedBy")
                .entityId(id, "id"))
                .throwWhenInvalid();
        Optional<StakeoutInfo> found = infos.getByName(id);
        // a missing entry and another naturalist's answer alike, each counted under its own name
        return methodObserver.state(s -> s
                .isPresent(found, "entryFound")
                .when(found.isPresent(), c -> c
                        .isTrue(observedBy.equals(found.get().observedBy()), "ownedByViewer")))
                .observe(Level.INFO)
                .whenValid(() -> found)
                .otherwise(Optional::empty)
                .map(info -> factory.assemble(List.of(info)).get(0));
    }

    @Override
    public List<Stakeout> forNaturalistAndIds(NaturalistName observedBy, Set<StakeoutId> ids) {
        observer.arguments("forNaturalistAndIds", i -> i
                .identifier(observedBy, "observedBy")
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        return factory.assemble(infos.getByNaturalistAndIds(observedBy, ids));
    }

    @Override
    public List<Stakeout> olderThan(NaturalistName observedBy, @Nullable JournalCursor cursor, Integer limit) {
        observer.arguments("olderThan", i -> i
                .identifier(observedBy, "observedBy")
                .valueObjectOrNull(cursor, "cursor")
                .atLeast(limit, 1, "limit")
                .atMost(limit, 100, "limit"))
                .throwWhenInvalid();
        return factory.assemble(infos.getByNaturalistOlderThan(observedBy, cursor, limit));
    }

    @Override
    public Page<Stakeout> forNaturalist(NaturalistName observedBy, PageRequest request) {
        observer.arguments("forNaturalist", i -> i
                .identifier(observedBy, "observedBy")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        return factory.assemble(infos.getByNaturalist(observedBy, request));
    }

    @Override
    public StakeoutCollection forNaturalistAndParticipants(NaturalistName observedBy, Set<EntityRef> subjects) {
        observer.arguments("forNaturalistAndParticipants", i -> i
                .identifier(observedBy, "observedBy")
                .valueObjectCollection(subjects, "subjects"))
                .throwWhenInvalid();
        return StakeoutCollection.of(factory.assemble(infos.getByNaturalistAndParticipants(observedBy, subjects)));
    }
}
