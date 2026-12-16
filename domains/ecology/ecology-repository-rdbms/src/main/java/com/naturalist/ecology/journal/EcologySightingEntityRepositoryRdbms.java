package com.naturalist.ecology.journal;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observation.Identification;
import com.naturalist.zone.ZoneId;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RDBMS adapter for {@link Sighting}s — a surrogate-UUID entity with three child tables (participants,
 * interactions, the identification's candidates). Every read assembles its parent rows plus one batched select per
 * child table, keyed on the id set, so a page costs four selects however many sightings it holds. Participant
 * references are stored flat and rebuilt through the {@link ParticipantRefCodec}; the whole subject set of
 * {@code getByNaturalistAndParticipants} resolves in one query. A zone's summary is two selects, the distinct
 * participant rows and the distinct interaction rows of the naturalist's sightings there, folded by
 * {@link ZoneSightings#fold}.
 *
 * <p>Each write spans several tables, so it runs through {@link EcologySightingTransaction} as one transaction.
 */
@DomainService
class EcologySightingEntityRepositoryRdbms
        extends AbstractEntityRepository<SightingId, Sighting>
        implements JournalRepository.SightingRepository {

    private final EcologySightingMapper mapper;
    private final EcologySightingTransaction transaction;
    private final ParticipantRefCodec codec;

    EcologySightingEntityRepositoryRdbms(EcologySightingMapper mapper, EcologySightingTransaction transaction,
                                         ParticipantRefCodec codec) {
        Objects.requireNonNull(mapper, "mapper");
        Objects.requireNonNull(transaction, "transaction");
        Objects.requireNonNull(codec, "codec");
        this.mapper = mapper;
        this.transaction = transaction;
        this.codec = codec;
    }

    @Override
    protected Optional<Sighting> doGetByName(SightingId id) {
        EcologySightingDbo dbo = mapper.selectById(NamedValues.value(id).toString());
        if (dbo == null) return Optional.empty();
        return Optional.of(assemble(List.of(dbo)).get(0));
    }

    @Override
    protected List<Sighting> doGetByNameSet(Set<SightingId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return assemble(mapper.selectByIdSet(ids));
    }

    @Override
    protected Page<Sighting> doGetPage(PageRequest request) {
        return EcologyPages.page(request, mapper::selectPage, mapper::countInWindow, this::assemble);
    }

    @Override
    protected void doInsert(Sighting entity) {
        transaction.insert(entity);
    }

    @Override
    protected void doUpdate(Sighting entity) {
        transaction.update(entity);
    }

    @Override
    protected Sighting doSave(Sighting entity) {
        transaction.save(entity);
        return entity;
    }

    @Override
    public List<Sighting> getByNaturalistOlderThan(NaturalistName observedBy, @Nullable JournalCursor cursor, Integer limit) {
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
    public Page<Sighting> getByNaturalist(NaturalistName observedBy, PageRequest request) {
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
    public List<Sighting> getByNaturalistAndParticipants(NaturalistName observedBy, Set<EntityRef> subjects) {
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
    public Page<Sighting> forNaturalistAndParticipant(NaturalistName observedBy, EntityRef participant,
                                                      PageRequest request) {
        observer().arguments("forNaturalistAndParticipant", i -> i
                .identifier(observedBy, "observedBy")
                .valueObject(participant, "participant")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        String owner = NamedValues.value(observedBy);
        EcologyRefKey key = new EcologyRefKey(participant.domain().value(), codec.rankOf(participant),
                NamedValues.value(participant.name()));
        return EcologyPages.page(request,
                (limit, offset) -> mapper.selectByNaturalistAndParticipantPage(owner, key, limit, offset),
                (skip, window) -> mapper.countByNaturalistAndParticipantInWindow(owner, key, skip, window),
                this::assemble);
    }

    @Override
    public Set<EntityRef> participantsOf(NaturalistName observedBy, DomainId domain) {
        observer().arguments("participantsOf", i -> i
                .identifier(observedBy, "observedBy")
                .valueObject(domain, "domain"))
                .throwWhenInvalid();
        // a stored subject the codec cannot resolve reads as null and is counted by the codec; it is left out
        return mapper.selectParticipantSubjects(NamedValues.value(observedBy), domain.value()).stream()
                .map(row -> codec.resolve(row.subjectDomain, row.subjectRank, row.subjectName))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    @Override
    public ZoneSightings summaryOfZone(NaturalistName observedBy, ZoneId zone) {
        MethodObserver methodObserver = observer().forMethod("summaryOfZone");
        methodObserver.arguments(i -> i
                .identifier(observedBy, "observedBy")
                .entityId(zone, "zone"))
                .throwWhenInvalid();
        String owner = NamedValues.value(observedBy);
        String zoneId = NamedValues.value(zone).toString();
        // a stored row whose reference, kind or ends fail their rules is counted at WARN and left out of the fold
        Map<SightingId, Set<EntityRef>> participants = mapper.selectZoneParticipants(owner, zoneId).stream()
                .map(row -> new ZoneRow<>(NamedValues.read(SightingId.class, row.sightingId),
                        codec.resolve(row.subjectDomain, row.subjectRank, row.subjectName)))
                .filter(methodObserver.validState(Level.WARN, (c, row) -> c
                        .entityId(row.sighting(), "sighting")
                        .valueObject(row.value(), "participant")))
                .collect(Collectors.groupingBy(ZoneRow::sighting,
                        Collectors.mapping(ZoneRow::value, Collectors.toSet())));
        Map<SightingId, List<Interaction>> interactions = mapper.selectZoneInteractions(owner, zoneId).stream()
                .map(row -> new ZoneRow<>(NamedValues.read(SightingId.class, row.sightingId), new Interaction(
                        codec.resolve(row.subjectDomain, row.subjectRank, row.subjectName),
                        Enums.named(InteractionKind.class, row.kind),
                        codec.resolve(row.objectDomain, row.objectRank, row.objectName))))
                .filter(methodObserver.validState(Level.WARN, (c, row) -> c
                        .entityId(row.sighting(), "sighting")
                        .valueObject(row.value(), "interaction")))
                .collect(Collectors.groupingBy(ZoneRow::sighting,
                        Collectors.mapping(ZoneRow::value, Collectors.toList())));
        return ZoneSightings.fold(zone, participants, interactions);
    }

    @Override
    public Page<Sighting> getByNaturalistZoneAndPair(NaturalistName observedBy, ZoneId zone, EntityRef first,
                                                     EntityRef second, PageRequest request) {
        observer().arguments("getByNaturalistZoneAndPair", i -> i
                .identifier(observedBy, "observedBy")
                .entityId(zone, "zone")
                .valueObject(first, "first")
                .valueObject(second, "second")
                .isTrue(first == null || !first.equals(second), "pairDistinct")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        String owner = NamedValues.value(observedBy);
        String zoneId = NamedValues.value(zone).toString();
        EcologyRefKey a = new EcologyRefKey(first.domain().value(), codec.rankOf(first),
                NamedValues.value(first.name()));
        EcologyRefKey b = new EcologyRefKey(second.domain().value(), codec.rankOf(second),
                NamedValues.value(second.name()));
        return EcologyPages.page(request,
                (limit, offset) -> mapper.selectByNaturalistZoneAndPairPage(owner, zoneId, a, b, limit, offset),
                (skip, window) -> mapper.countByNaturalistZoneAndPairInWindow(owner, zoneId, a, b, skip, window),
                this::assemble);
    }

    @Override
    public List<Sighting> getByNaturalistAndIds(NaturalistName observedBy, Set<SightingId> ids) {
        observer().arguments("getByNaturalistAndIds", i -> i
                .identifier(observedBy, "observedBy")
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        if (ids.isEmpty()) return List.of();
        List<String> keys = ids.stream().map(id -> NamedValues.value(id).toString()).toList();
        return assemble(mapper.selectByNaturalistAndIds(NamedValues.value(observedBy), keys));
    }

    @Override
    public void delete(SightingId id) {
        observer().arguments("delete", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        getByName(id).ifPresent(transaction::delete);
    }

    /** Assemble sightings from parent rows plus one batched load per child table, ordered by ordinal. */
    private List<Sighting> assemble(List<EcologySightingDbo> parents) {
        if (parents.isEmpty()) return List.of();
        Set<String> ids = parents.stream().map(p -> p.id).collect(Collectors.toSet());
        Map<String, List<Participant>> participants = mapper.selectParticipants(ids).stream()
                .collect(Collectors.groupingBy(p -> p.sightingId,
                        Collectors.mapping(p -> p.toParticipant(codec), Collectors.toList())));
        Map<String, List<Interaction>> interactions = mapper.selectInteractions(ids).stream()
                .collect(Collectors.groupingBy(p -> p.sightingId,
                        Collectors.mapping(p -> p.toInteraction(codec), Collectors.toList())));
        Map<String, List<Identification.Candidate>> candidates = mapper.selectCandidates(ids).stream()
                .collect(Collectors.groupingBy(c -> c.sightingId,
                        Collectors.mapping(EcologySightingCandidateDbo::toCandidate, Collectors.toList())));
        return parents.stream()
                .map(p -> p.toEntity(
                        participants.getOrDefault(p.id, List.of()),
                        interactions.getOrDefault(p.id, List.of()),
                        candidates.getOrDefault(p.id, List.of())))
                .toList();
    }

    /** One stored row of a zone read: the sighting it belongs to and the value rebuilt from it. */
    private record ZoneRow<T>(@Nullable SightingId sighting, T value) {
    }
}
