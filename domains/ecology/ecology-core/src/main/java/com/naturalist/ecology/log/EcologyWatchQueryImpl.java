package com.naturalist.ecology.log;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.WatchId;
import com.naturalist.ecology.log.LogEntityCollections.WatchCollection;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.MethodObserver;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Thin adapter for {@link LogQuery.WatchQuery}: observe, dispatch, delegate (ADR-010).
 */
@DomainService
class EcologyWatchQueryImpl
        extends AbstractEntityQuery<WatchId, Watch, WatchCollection, LogRepository.WatchRepository>
        implements LogQuery.WatchQuery {

    EcologyWatchQueryImpl(LogRepository.WatchRepository repository) {
        super(repository);
    }

    @Override
    public WatchCollection findByNameSet(Set<WatchId> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return WatchCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public Optional<Watch> forNaturalistAndId(NaturalistName observedBy, WatchId id) {
        MethodObserver methodObserver = observer().forMethod("forNaturalistAndId");
        methodObserver.arguments(i -> i
                .identifier(observedBy, "observedBy")
                .entityId(id, "id"))
                .throwWhenInvalid();
        return EcologyEntries.visibleTo(methodObserver, repository().getByName(id), Watch::observedBy, observedBy);
    }

    @Override
    public List<Watch> forNaturalistAndIds(NaturalistName observedBy, Set<WatchId> ids) {
        observer().arguments("forNaturalistAndIds", i -> i
                .identifier(observedBy, "observedBy")
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        return repository().getByNaturalistAndIds(observedBy, ids);
    }

    @Override
    public List<Watch> olderThan(NaturalistName observedBy, @Nullable LogCursor cursor, Integer limit) {
        observer().arguments("olderThan", i -> i
                .identifier(observedBy, "observedBy")
                .valueObjectOrNull(cursor, "cursor")
                .atLeast(limit, 1, "limit")
                .atMost(limit, 100, "limit"))
                .throwWhenInvalid();
        return repository().getByNaturalistOlderThan(observedBy, cursor, limit);
    }

    @Override
    public Page<Watch> forNaturalist(NaturalistName observedBy, PageRequest request) {
        observer().arguments("forNaturalist", i -> i
                .identifier(observedBy, "observedBy")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        return repository().getByNaturalist(observedBy, request);
    }

    @Override
    public WatchCollection forNaturalistAndParticipants(NaturalistName observedBy, Set<EntityRef> subjects) {
        observer().arguments("forNaturalistAndParticipants", i -> i
                .identifier(observedBy, "observedBy")
                .valueObjectCollection(subjects, "subjects"))
                .throwWhenInvalid();
        return WatchCollection.of(repository().getByNaturalistAndParticipants(observedBy, subjects));
    }
}
