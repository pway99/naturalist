package com.naturalist.ecology.journal;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.journal.JournalEntityCollections.SightingCollection;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.zone.ZoneId;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Thin adapter for {@link JournalQuery.SightingQuery}: observe, dispatch, delegate (ADR-010).
 */
@DomainService
class EcologySightingQueryImpl
        extends AbstractEntityQuery<SightingId, Sighting, SightingCollection, JournalRepository.SightingRepository>
        implements JournalQuery.SightingQuery {

    EcologySightingQueryImpl(JournalRepository.SightingRepository repository) {
        super(repository);
    }

    @Override
    public SightingCollection findByNameSet(Set<SightingId> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return SightingCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public Optional<Sighting> forNaturalistAndId(NaturalistName observedBy, SightingId id) {
        MethodObserver methodObserver = observer().forMethod("forNaturalistAndId");
        methodObserver.arguments(i -> i
                .identifier(observedBy, "observedBy")
                .entityId(id, "id"))
                .throwWhenInvalid();
        Optional<Sighting> found = repository().getByName(id);
        // a missing entry and another naturalist's answer alike, each counted under its own name
        return methodObserver.state(s -> s
                .isPresent(found, "entryFound")
                .when(found.isPresent(), c -> c
                        .isTrue(observedBy.equals(found.get().observedBy()), "ownedByViewer")))
                .observe(Level.INFO)
                .whenValid(() -> found)
                .otherwise(Optional::empty);
    }

    @Override
    public List<Sighting> forNaturalistAndIds(NaturalistName observedBy, Set<SightingId> ids) {
        observer().arguments("forNaturalistAndIds", i -> i
                .identifier(observedBy, "observedBy")
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        return repository().getByNaturalistAndIds(observedBy, ids);
    }

    @Override
    public List<Sighting> olderThan(NaturalistName observedBy, @Nullable JournalCursor cursor, Integer limit) {
        observer().arguments("olderThan", i -> i
                .identifier(observedBy, "observedBy")
                .valueObjectOrNull(cursor, "cursor")
                .atLeast(limit, 1, "limit")
                .atMost(limit, 100, "limit"))
                .throwWhenInvalid();
        return repository().getByNaturalistOlderThan(observedBy, cursor, limit);
    }

    @Override
    public Page<Sighting> forNaturalist(NaturalistName observedBy, PageRequest request) {
        observer().arguments("forNaturalist", i -> i
                .identifier(observedBy, "observedBy")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        return repository().getByNaturalist(observedBy, request);
    }

    @Override
    public SightingCollection forNaturalistAndParticipants(NaturalistName observedBy, Set<EntityRef> subjects) {
        observer().arguments("forNaturalistAndParticipants", i -> i
                .identifier(observedBy, "observedBy")
                .valueObjectCollection(subjects, "subjects"))
                .throwWhenInvalid();
        return SightingCollection.of(repository().getByNaturalistAndParticipants(observedBy, subjects));
    }

    @Override
    public Page<Sighting> forNaturalistAndParticipant(NaturalistName observedBy, EntityRef participant,
                                                      PageRequest request) {
        observer().arguments("forNaturalistAndParticipant", i -> i
                .identifier(observedBy, "observedBy")
                .valueObject(participant, "participant")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        return repository().forNaturalistAndParticipant(observedBy, participant, request);
    }

    @Override
    public Set<EntityRef> participantsOf(NaturalistName observedBy, DomainId domain) {
        observer().arguments("participantsOf", i -> i
                .identifier(observedBy, "observedBy")
                .valueObject(domain, "domain"))
                .throwWhenInvalid();
        return repository().participantsOf(observedBy, domain);
    }

    @Override
    public ZoneSightings inZone(NaturalistName observedBy, ZoneId zone) {
        observer().arguments("inZone", i -> i
                .identifier(observedBy, "observedBy")
                .entityId(zone, "zone"))
                .throwWhenInvalid();
        return repository().summaryOfZone(observedBy, zone);
    }

    @Override
    public Page<Sighting> inZoneForPair(NaturalistName observedBy, ZoneId zone, EntityRef first, EntityRef second,
                                        PageRequest request) {
        observer().arguments("inZoneForPair", i -> i
                .identifier(observedBy, "observedBy")
                .entityId(zone, "zone")
                .valueObject(first, "first")
                .valueObject(second, "second")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        return repository().getByNaturalistZoneAndPair(observedBy, zone, first, second, request);
    }
}
