package com.naturalist.ecology.journal;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.zone.ZoneId;

import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * In-memory {@link JournalRepository.SightingRepository} backed by {@link EcologySightingTestEntitySource}.
 */
@MockDomainService
class EcologySightingRepositoryMock
        extends AbstractTestEntityRepository<SightingId, Sighting, EcologySightingTestEntitySource>
        implements JournalRepository.SightingRepository {

    private final NaturalistDatabase database;

    EcologySightingRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
        this.database = naturalistDatabase;
    }

    @Override
    public List<Sighting> getByNaturalistOlderThan(NaturalistName observedBy, @Nullable JournalCursor cursor, Integer limit) {
        observer().arguments("getByNaturalistOlderThan", i -> i
                .identifier(observedBy, "observedBy")
                .valueObjectOrNull(cursor, "cursor")
                .atLeast(limit, 1, "limit")
                .atMost(limit, 100, "limit"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(entry -> observedBy.equals(entry.observedBy()))
                .filter(entry -> cursor == null || cursor.admits(entry.observedOn(), NamedValues.value(entry.id())))
                .sorted(Comparator.comparing(Sighting::observedOn, Comparator.reverseOrder())
                        .thenComparing(entry -> entry.id().toString()))
                .limit(limit)
                .toList();
    }

    @Override
    public Page<Sighting> getByNaturalist(NaturalistName observedBy, PageRequest request) {
        observer().arguments("getByNaturalist", i -> i
                .identifier(observedBy, "observedBy")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        List<Sighting> newestFirst = testEntitySource().entityStream()
                .filter(sighting -> observedBy.equals(sighting.observedBy()))
                .sorted(Comparator.comparing(Sighting::observedOn, Comparator.reverseOrder())
                        .thenComparing(sighting -> sighting.id().toString()))
                .toList();
        return EcologyPaging.page(newestFirst, request);
    }

    @Override
    public List<Sighting> getByNaturalistAndParticipants(NaturalistName observedBy, Set<EntityRef> subjects) {
        observer().arguments("getByNaturalistAndParticipants", i -> i
                .identifier(observedBy, "observedBy")
                .valueObjectCollection(subjects, "subjects"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(sighting -> observedBy.equals(sighting.observedBy()))
                .filter(sighting -> sighting.participants().stream()
                        .anyMatch(participant -> subjects.contains(participant.subject())))
                .toList();
    }

    @Override
    public Page<Sighting> forNaturalistAndParticipant(NaturalistName observedBy, EntityRef participant,
                                                      PageRequest request) {
        observer().arguments("forNaturalistAndParticipant", i -> i
                .identifier(observedBy, "observedBy")
                .valueObject(participant, "participant")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        List<Sighting> newestFirst = testEntitySource().entityStream()
                .filter(sighting -> observedBy.equals(sighting.observedBy()))
                .filter(sighting -> sighting.participants().stream()
                        .anyMatch(entry -> participant.equals(entry.subject())))
                .sorted(Comparator.comparing(Sighting::observedOn, Comparator.reverseOrder())
                        .thenComparing(sighting -> sighting.id().toString()))
                .toList();
        return EcologyPaging.page(newestFirst, request);
    }

    @Override
    public Set<EntityRef> participantsOf(NaturalistName observedBy, DomainId domain) {
        MethodObserver methodObserver = observer().forMethod("participantsOf");
        methodObserver.arguments(i -> i
                .identifier(observedBy, "observedBy")
                .valueObject(domain, "domain"))
                .throwWhenInvalid();
        // a stored entry that fails its rules is counted at WARN and skipped (Pat, 2026-12-14)
        return testEntitySource().entityStream()
                .filter(sighting -> observedBy.equals(sighting.observedBy()))
                .filter(methodObserver.validState(Level.WARN, (c, sighting) -> c.notNull(sighting.participants(), "participants")))
                .flatMap(sighting -> sighting.participants().stream())
                .filter(methodObserver.validState(Level.WARN, (c, participant) -> c.valueObject(participant, "participant")))
                .map(Participant::subject)
                .filter(subject -> domain.value().equals(subject.domain().value()))
                .collect(Collectors.toSet());
    }

    @Override
    public ZoneSightings summaryOfZone(NaturalistName observedBy, ZoneId zone) {
        MethodObserver methodObserver = observer().forMethod("summaryOfZone");
        methodObserver.arguments(i -> i
                .identifier(observedBy, "observedBy")
                .entityId(zone, "zone"))
                .throwWhenInvalid();
        // a stored entry that fails its rules is counted at WARN and skipped, as participantsOf does
        List<Sighting> inZone = testEntitySource().entityStream()
                .filter(sighting -> observedBy.equals(sighting.observedBy()))
                .filter(sighting -> zone.equals(sighting.zone()))
                .filter(methodObserver.validState(Level.WARN, (c, sighting) -> c.observable(sighting, "sighting")))
                .toList();
        Map<SightingId, Set<EntityRef>> participants = new HashMap<>();
        Map<SightingId, List<Interaction>> interactions = new HashMap<>();
        for (Sighting sighting : inZone) {
            participants.put(sighting.id(), sighting.participants().stream()
                    .map(Participant::subject)
                    .collect(Collectors.toSet()));
            interactions.put(sighting.id(), sighting.interactions());
        }
        return ZoneSightings.fold(zone, participants, interactions);
    }

    @Override
    public Page<Sighting> getByNaturalistZoneAndPair(NaturalistName observedBy, ZoneId zone, EntityRef first,
                                                     EntityRef second, PageRequest request) {
        MethodObserver methodObserver = observer().forMethod("getByNaturalistZoneAndPair");
        methodObserver.arguments(i -> i
                .identifier(observedBy, "observedBy")
                .entityId(zone, "zone")
                .valueObject(first, "first")
                .valueObject(second, "second")
                .isTrue(first == null || !first.equals(second), "pairDistinct")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        Set<EntityRef> pair = Set.of(first, second);
        // a stored entry that fails its rules is counted at WARN and skipped, as summaryOfZone does
        List<Sighting> newestFirst = testEntitySource().entityStream()
                .filter(sighting -> observedBy.equals(sighting.observedBy()))
                .filter(sighting -> zone.equals(sighting.zone()))
                .filter(methodObserver.validState(Level.WARN, (c, sighting) -> c.observable(sighting, "sighting")))
                .filter(sighting -> sighting.interactions().stream()
                        .anyMatch(interaction -> pair.contains(interaction.subject())
                                && pair.contains(interaction.object())))
                .sorted(Comparator.comparing(Sighting::observedOn, Comparator.reverseOrder())
                        .thenComparing(sighting -> sighting.id().toString()))
                .toList();
        return EcologyPaging.page(newestFirst, request);
    }

    @Override
    public List<Sighting> getByNaturalistAndIds(NaturalistName observedBy, Set<SightingId> ids) {
        observer().arguments("getByNaturalistAndIds", i -> i
                .identifier(observedBy, "observedBy")
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(entry -> observedBy.equals(entry.observedBy()))
                .filter(entry -> ids.contains(entry.id()))
                .toList();
    }

    @Override
    public void delete(SightingId id) {
        observer().arguments("delete", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        // load the photo source first, so its rows still referencing this sighting are seen, as the database's own key would
        database.getNamed(EcologySightingPhotoTestEntitySource.class);
        EcologyStoryTestEntitySource stories = database.getNamed(EcologyStoryTestEntitySource.class);
        // the stories that link it, read in one pass, so the delete can take the link out of each as the rdbms key does
        List<Story> linking = stories.entityStream()
                .filter(story -> story.sightings().contains(id))
                .toList();
        int removed = testEntitySource().delete(Set.of(id));
        if (removed > 0) {
            linking.forEach(story -> stories.update(story.withoutSighting(id)));
        }
    }
}
