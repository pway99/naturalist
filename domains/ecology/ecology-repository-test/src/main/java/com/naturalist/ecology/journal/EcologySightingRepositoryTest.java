package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.Identification;
import com.naturalist.plants.PlantsDomain;
import com.naturalist.zone.TestZoneIdentifiers;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link JournalRepository.SightingRepository}: the inherited {@link EntityRepositoryTest}
 * cases (ADR-002), plus the owner-scoped reads and the delete.
 */
interface EcologySightingRepositoryTest extends EntityRepositoryTest<SightingId, Sighting> {

    @Override
    JournalRepository.SightingRepository repository();

    @Override
    default TestEntitySource<SightingId, Sighting> source() {
        return db.getNamed(EcologySightingTestEntitySource.class);
    }

    @Override
    default SightingId notFoundName() {
        return TestEcologyIdentifiers.NotFound.sighting;
    }

    @Override
    default List<SightingId> knownEntityNames() {
        return List.of(
                TestEcologyIdentifiers.Sightings.PipevineLarvae.id,
                TestEcologyIdentifiers.Sightings.BeeOnBorage.id);
    }

    @Override
    default Sighting newEntity() {
        return new Sighting(
                SightingId.create(),
                TestEcologyIdentifiers.Naturalists.Patrick.name,
                List.of(new Participant(EcologyFixtureRefs.BORAGE, null, null)),
                List.of(),
                Instant.parse("2026-04-20T12:00:00Z"),
                null,
                null,
                null,
                null,
                null);
    }

    @Override
    default Sighting ghostEntity() {
        return newEntity().withNotes("a sighting nobody stored");
    }

    @Override
    default Sighting modifiedEntity(Sighting original) {
        return new Sighting(
                original.id(),
                original.observedBy(),
                List.of(
                        new Participant(EcologyFixtureRefs.HONEY_BEE, 7, "adult"),
                        new Participant(EcologyFixtureRefs.WHITE_CLOVER, null, null)),
                List.of(new Interaction(EcologyFixtureRefs.HONEY_BEE,
                        InteractionKind.POLLEN_FROM, EcologyFixtureRefs.WHITE_CLOVER)),
                Instant.parse("2026-04-21T09:30:00Z"),
                TestZoneIdentifiers.Zone.Box1.id,
                null,
                GridCell.of(1092, -2945),
                "changed",
                new Identification(0.9, "changed", List.of()));
    }

    /**
     * Removes the photo rows of a sighting from wherever this adapter keeps them, so the sighting can go. The
     * default deletes them from the in-memory photo source; an adapter with its own storage overrides it to
     * delete through its photo repository.
     */
    default void deletePhotos(Set<SightingPhotoId> photos) {
        db.getNamed(EcologySightingPhotoTestEntitySource.class).delete(photos);
    }

    // =========================================================================
    // getByNaturalistOlderThan
    // =========================================================================

    @Test
    default void getByNaturalistOlderThan_nullNaturalist() {
        assertThatThrownBy(() -> repository().getByNaturalistOlderThan(null, null, 5))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("observedBy");
    }

    @Test
    default void getByNaturalistOlderThan_limitBelowOne() {
        assertThatThrownBy(() -> repository().getByNaturalistOlderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 0))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("limit");
    }

    @Test
    default void getByNaturalistOlderThan_limitOverTheCap() {
        assertThatThrownBy(() -> repository().getByNaturalistOlderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 101))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("limit");
    }

    @Test
    default void getByNaturalistOlderThan_nullLimit() {
        assertThatThrownBy(() -> repository().getByNaturalistOlderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("limit");
    }

    @Test
    default void getByNaturalistOlderThan_naturalistWithNone_returnsEmpty() {
        assertThat(repository().getByNaturalistOlderThan(
                TestEcologyIdentifiers.Naturalists.NotFound.name, null, 5)).isEmpty();
    }

    @Test
    default void getByNaturalistOlderThan_noCursor_returnsNewestFirstUpToTheLimit() {
        List<Sighting> all = repository().getByNaturalistOlderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 100);
        List<Sighting> two = repository().getByNaturalistOlderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 2);

        assertThat(all).hasSizeGreaterThanOrEqualTo(2)
                .isSortedAccordingTo(Comparator.comparing(Sighting::observedOn).reversed());
        assertThat(two).containsExactlyElementsOf(all.subList(0, 2));
    }

    @Test
    default void getByNaturalistOlderThan_cursor_returnsOnlyWhatComesAfterIt() {
        List<Sighting> all = repository().getByNaturalistOlderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 100);
        Sighting first = all.get(0);

        List<Sighting> rest = repository().getByNaturalistOlderThan(TestEcologyIdentifiers.Naturalists.Patrick.name,
                new JournalCursor(first.observedOn(), NamedValues.value(first.id())), 100);

        assertThat(rest).containsExactlyElementsOf(all.subList(1, all.size()));
    }

    /** Entries of one instant keep a stable order (by id), so a cursor between two of them skips neither. */
    @Test
    default void getByNaturalistOlderThan_entriesAtOneInstant_areOrderedById_andACursorBetweenThemSkipsNeither() {
        Sighting one = newEntity();
        Sighting two = newEntity();
        repository().insert(one);
        repository().insert(two);
        List<Sighting> all = repository().getByNaturalistOlderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 100);
        int tied = IntStream.range(0, all.size())
                .filter(index -> all.get(index).observedOn().equals(one.observedOn()))
                .findFirst().orElseThrow();

        assertThat(all.get(tied + 1).observedOn()).isEqualTo(one.observedOn());
        assertThat(NamedValues.value(all.get(tied).id()).toString()).isLessThan(NamedValues.value(all.get(tied + 1).id()).toString());
        assertThat(repository().getByNaturalistOlderThan(TestEcologyIdentifiers.Naturalists.Patrick.name,
                new JournalCursor(all.get(tied).observedOn(), NamedValues.value(all.get(tied).id())), 100))
                .containsExactlyElementsOf(all.subList(tied + 1, all.size()));
        assertThat(repository().getByNaturalistOlderThan(TestEcologyIdentifiers.Naturalists.Patrick.name,
                new JournalCursor(all.get(tied + 1).observedOn(), NamedValues.value(all.get(tied + 1).id())), 100))
                .containsExactlyElementsOf(all.subList(tied + 2, all.size()));
    }

    // =========================================================================
    // getByNaturalist
    // =========================================================================

    @Test
    default void getByNaturalist_nullNaturalist() {
        assertThatThrownBy(() -> repository().getByNaturalist(null, PageRequest.first(1)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("observedBy");
    }

    @Test
    default void getByNaturalist_nullRequest() {
        assertThatThrownBy(() -> repository().getByNaturalist(TestEcologyIdentifiers.Naturalists.Patrick.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("request");
    }

    @Test
    default void getByNaturalist_naturalistWithNoSightings_returnsEmptyPage() {
        Page<Sighting> page = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.NotFound.name, PageRequest.first(5));

        assertThat(page.isEmpty()).isTrue();
        assertThat(page.hasNext()).isFalse();
    }

    @Test
    default void getByNaturalist_returnsOnlyThatNaturalistsSightings() {
        Page<Sighting> page = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Delia.name, PageRequest.first(10));

        assertThat(page.content()).extracting(Sighting::id).containsExactly(
                TestEcologyIdentifiers.Sightings.SchoolVisitBee.id,
                TestEcologyIdentifiers.Sightings.DeliaBoxNectar.id);
    }

    /** Newest first, one sighting a page: the second page is the second newest, and past the sixth there is none. */
    @Test
    default void getByNaturalist_pagesNewestFirst() {
        Page<Sighting> first = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(0, 1));
        Page<Sighting> second = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(1, 1));
        Page<Sighting> third = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(2, 1));
        Page<Sighting> fourth = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(3, 1));
        Page<Sighting> beyond = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(6, 1));

        assertThat(first.content()).extracting(Sighting::id)
                .containsExactly(TestEcologyIdentifiers.Sightings.EggLaying.id);
        assertThat(first.hasNext()).isTrue();
        assertThat(second.content()).extracting(Sighting::id)
                .containsExactly(TestEcologyIdentifiers.Sightings.BeeOnBorage.id);
        assertThat(second.hasNext()).isTrue();
        assertThat(third.content()).extracting(Sighting::id)
                .containsExactly(TestEcologyIdentifiers.Sightings.PipevineLarvae.id);
        assertThat(third.hasNext()).isTrue();
        // the three Box 1 sightings are older than all three above
        assertThat(fourth.content()).extracting(Sighting::id)
                .containsExactly(TestEcologyIdentifiers.Sightings.BoxSwallowtail.id);
        assertThat(beyond.isEmpty()).isTrue();
    }

    @Test
    default void getByNaturalist_lookaheadCountsThePagesThatRemain() {
        Page<Sighting> first = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(0, 1, 5));

        assertThat(first.pagesAheadKnown()).isEqualTo(5);
        assertThat(first.moreBeyondLookahead()).isFalse();
    }

    // =========================================================================
    // getByNaturalistAndParticipants
    // =========================================================================

    @Test
    default void getByNaturalistAndParticipants_nullNaturalist() {
        assertThatThrownBy(() -> repository().getByNaturalistAndParticipants(null, Set.of()))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("observedBy");
    }

    @Test
    default void getByNaturalistAndParticipants_nullSubjects() {
        assertThatThrownBy(() -> repository().getByNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("subjects");
    }

    @Test
    default void getByNaturalistAndParticipants_noSubjects_returnsEmpty() {
        assertThat(repository().getByNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name, Set.of())).isEmpty();
    }

    @Test
    default void getByNaturalistAndParticipants_subjectNobodyMet_returnsEmpty() {
        assertThat(repository().getByNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name, Set.of(EcologyFixtureRefs.WHITE_CLOVER))).isEmpty();
    }

    /** Borage is in Patrick's three bee sightings and in Delia's two; Patrick's read returns his own only. */
    @Test
    default void getByNaturalistAndParticipants_returnsOnlyTheOwnersEntries() {
        List<Sighting> result = repository().getByNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name, Set.of(EcologyFixtureRefs.BORAGE));

        assertThat(result).extracting(Sighting::id).containsExactlyInAnyOrder(
                TestEcologyIdentifiers.Sightings.BeeOnBorage.id,
                TestEcologyIdentifiers.Sightings.BoxNectar.id,
                TestEcologyIdentifiers.Sightings.BoxVisitAndPollen.id);
    }

    /** The plant is the second participant of both pipevine sightings, and any of several subjects matches. */
    @Test
    default void getByNaturalistAndParticipants_anyOfTheSubjectsMatches() {
        Set<EntityRef> subjects = Set.of(EcologyFixtureRefs.CALIFORNIA_PIPEVINE, EcologyFixtureRefs.HONEY_BEE);

        List<Sighting> result = repository().getByNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name, subjects);

        assertThat(result).extracting(Sighting::id).containsExactlyInAnyOrder(
                TestEcologyIdentifiers.Sightings.PipevineLarvae.id,
                TestEcologyIdentifiers.Sightings.BeeOnBorage.id,
                TestEcologyIdentifiers.Sightings.EggLaying.id,
                TestEcologyIdentifiers.Sightings.BoxNectar.id,
                TestEcologyIdentifiers.Sightings.BoxVisitAndPollen.id);
    }

    // =========================================================================
    // forNaturalistAndParticipant
    // =========================================================================

    @Test
    default void forNaturalistAndParticipant_onlyOwnersSightingsOfThatRef_newestFirst() {
        Page<Sighting> page = repository().forNaturalistAndParticipant(
                TestEcologyIdentifiers.Naturalists.Patrick.name, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                PageRequest.first(10));

        assertThat(page.content()).extracting(Sighting::id).containsExactly(
                TestEcologyIdentifiers.Sightings.EggLaying.id,
                TestEcologyIdentifiers.Sightings.PipevineLarvae.id,
                TestEcologyIdentifiers.Sightings.BoxSwallowtail.id);
        assertThat(page.hasNext()).isFalse();
        // Delia's sighting names the bee and borage, and Patrick's bee sighting is hers to leave out
        assertThat(repository().forNaturalistAndParticipant(TestEcologyIdentifiers.Naturalists.Delia.name,
                EcologyFixtureRefs.HONEY_BEE, PageRequest.first(10)).content())
                .extracting(Sighting::id).containsExactly(TestEcologyIdentifiers.Sightings.SchoolVisitBee.id,
                TestEcologyIdentifiers.Sightings.DeliaBoxNectar.id);
        assertThat(repository().forNaturalistAndParticipant(TestEcologyIdentifiers.Naturalists.Delia.name,
                EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, PageRequest.first(10)).isEmpty()).isTrue();
    }

    @Test
    default void forNaturalistAndParticipant_pages() {
        Page<Sighting> first = repository().forNaturalistAndParticipant(
                TestEcologyIdentifiers.Naturalists.Patrick.name, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                PageRequest.of(0, 1, 3));
        Page<Sighting> second = repository().forNaturalistAndParticipant(
                TestEcologyIdentifiers.Naturalists.Patrick.name, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                PageRequest.of(1, 1));
        Page<Sighting> third = repository().forNaturalistAndParticipant(
                TestEcologyIdentifiers.Naturalists.Patrick.name, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                PageRequest.of(2, 1));
        Page<Sighting> beyond = repository().forNaturalistAndParticipant(
                TestEcologyIdentifiers.Naturalists.Patrick.name, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                PageRequest.of(3, 1));

        assertThat(first.content()).extracting(Sighting::id)
                .containsExactly(TestEcologyIdentifiers.Sightings.EggLaying.id);
        assertThat(first.hasNext()).isTrue();
        assertThat(first.pagesAheadKnown()).isEqualTo(2);
        assertThat(first.moreBeyondLookahead()).isFalse();
        assertThat(second.content()).extracting(Sighting::id)
                .containsExactly(TestEcologyIdentifiers.Sightings.PipevineLarvae.id);
        assertThat(second.hasNext()).isTrue();
        assertThat(third.content()).extracting(Sighting::id)
                .containsExactly(TestEcologyIdentifiers.Sightings.BoxSwallowtail.id);
        assertThat(third.hasNext()).isFalse();
        assertThat(beyond.isEmpty()).isTrue();
    }

    @Test
    default void forNaturalistAndParticipant_refNobodyMet_returnsEmptyPage() {
        assertThat(repository().forNaturalistAndParticipant(TestEcologyIdentifiers.Naturalists.Patrick.name,
                EcologyFixtureRefs.WHITE_CLOVER, PageRequest.first(10)).isEmpty()).isTrue();
    }

    @Test
    default void forNaturalistAndParticipant_nullArguments_refused() {
        assertThatThrownBy(() -> repository().forNaturalistAndParticipant(
                null, EcologyFixtureRefs.BORAGE, PageRequest.first(1)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("observedBy");
        assertThatThrownBy(() -> repository().forNaturalistAndParticipant(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, PageRequest.first(1)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("participant");
        assertThatThrownBy(() -> repository().forNaturalistAndParticipant(
                TestEcologyIdentifiers.Naturalists.Patrick.name, EcologyFixtureRefs.BORAGE, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("request");
    }

    // =========================================================================
    // participantsOf
    // =========================================================================

    @Test
    default void participantsOf_distinctRefsOfThatDomain() {
        assertThat(repository().participantsOf(TestEcologyIdentifiers.Naturalists.Patrick.name, new InsectsDomain()))
                .containsExactlyInAnyOrder(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, EcologyFixtureRefs.HONEY_BEE);
        assertThat(repository().participantsOf(TestEcologyIdentifiers.Naturalists.Patrick.name, new PlantsDomain()))
                .containsExactlyInAnyOrder(EcologyFixtureRefs.CALIFORNIA_PIPEVINE, EcologyFixtureRefs.BORAGE);
        // the swallowtail is in two of Patrick's sightings and counted once; Delia's journal is her own
        assertThat(repository().participantsOf(TestEcologyIdentifiers.Naturalists.Delia.name, new InsectsDomain()))
                .containsExactly(EcologyFixtureRefs.HONEY_BEE);
        assertThat(repository().participantsOf(TestEcologyIdentifiers.Naturalists.NotFound.name, new InsectsDomain()))
                .isEmpty();
    }

    @Test
    default void participantsOf_nullArguments_refused() {
        assertThatThrownBy(() -> repository().participantsOf(null, new InsectsDomain()))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("observedBy");
        assertThatThrownBy(() -> repository().participantsOf(TestEcologyIdentifiers.Naturalists.Patrick.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("domain");
    }

    // =========================================================================
    // summaryOfZone
    // =========================================================================

    /**
     * Box 1 holds three of Patrick's sightings (bee on borage; borage visiting bee with the bee on its pollen; the
     * swallowtail alone) and one of Delia's. His bee on borage in the back yard is another zone's.
     */
    @Test
    default void summaryOfZone_countsOnlyTheViewersSightingsInThatZone() {
        ZoneSightings summary = repository().summaryOfZone(
                TestEcologyIdentifiers.Naturalists.Patrick.name, TestZoneIdentifiers.Zone.Box1.id);

        assertThat(summary.zone()).isEqualTo(TestZoneIdentifiers.Zone.Box1.id);
        // by sightings, then by reference: insects before plants
        assertThat(summary.participants()).containsExactly(
                new ParticipantSeen(EcologyFixtureRefs.HONEY_BEE, 2),
                new ParticipantSeen(EcologyFixtureRefs.BORAGE, 2),
                new ParticipantSeen(EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, 1));
        assertThat(summary.pairs()).containsExactly(new PairSeen(
                EcologyFixtureRefs.HONEY_BEE, EcologyFixtureRefs.BORAGE,
                Map.of(InteractionKind.NECTAR_FROM, 1, InteractionKind.VISITS, 1, InteractionKind.POLLEN_FROM, 1),
                2));
    }

    @Test
    default void summaryOfZone_otherNaturalist() {
        ZoneSightings summary = repository().summaryOfZone(
                TestEcologyIdentifiers.Naturalists.Delia.name, TestZoneIdentifiers.Zone.Box1.id);

        assertThat(summary.participants()).containsExactlyInAnyOrder(
                new ParticipantSeen(EcologyFixtureRefs.HONEY_BEE, 1),
                new ParticipantSeen(EcologyFixtureRefs.BORAGE, 1));
        assertThat(summary.pairs()).singleElement().satisfies(pair -> {
            assertThat(pair.first()).isEqualTo(EcologyFixtureRefs.HONEY_BEE);
            assertThat(pair.second()).isEqualTo(EcologyFixtureRefs.BORAGE);
            assertThat(pair.sightings()).isEqualTo(1);
            assertThat(pair.kinds()).isEqualTo(Map.of(InteractionKind.NECTAR_FROM, 1));
        });
    }

    @Test
    default void summaryOfZone_emptyZone() {
        ZoneSightings summary = repository().summaryOfZone(
                TestEcologyIdentifiers.Naturalists.Patrick.name, TestZoneIdentifiers.Zone.NotFound.id);

        assertThat(summary.zone()).isEqualTo(TestZoneIdentifiers.Zone.NotFound.id);
        assertThat(summary.participants()).isEmpty();
        assertThat(summary.pairs()).isEmpty();
    }

    @Test
    default void summaryOfZone_nullArguments_refused() {
        assertThatThrownBy(() -> repository().summaryOfZone(null, TestZoneIdentifiers.Zone.Box1.id))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("observedBy");
        assertThatThrownBy(() -> repository().summaryOfZone(TestEcologyIdentifiers.Naturalists.Patrick.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("zone");
    }

    // =========================================================================
    // getByNaturalistZoneAndPair
    // =========================================================================

    /** The pair in either order, and the interaction in either direction; his back-yard bee on borage is left out. */
    @Test
    default void getByNaturalistZoneAndPair_bothDirections_newestFirst() {
        Page<Sighting> beeFirst = repository().getByNaturalistZoneAndPair(
                TestEcologyIdentifiers.Naturalists.Patrick.name, TestZoneIdentifiers.Zone.Box1.id,
                EcologyFixtureRefs.HONEY_BEE, EcologyFixtureRefs.BORAGE, PageRequest.first(10));
        Page<Sighting> borageFirst = repository().getByNaturalistZoneAndPair(
                TestEcologyIdentifiers.Naturalists.Patrick.name, TestZoneIdentifiers.Zone.Box1.id,
                EcologyFixtureRefs.BORAGE, EcologyFixtureRefs.HONEY_BEE, PageRequest.first(10));

        assertThat(beeFirst.content()).extracting(Sighting::id).containsExactly(
                TestEcologyIdentifiers.Sightings.BoxVisitAndPollen.id,
                TestEcologyIdentifiers.Sightings.BoxNectar.id);
        assertThat(beeFirst.hasNext()).isFalse();
        assertThat(borageFirst.content()).isEqualTo(beeFirst.content());
    }

    @Test
    default void getByNaturalistZoneAndPair_pages() {
        Page<Sighting> first = repository().getByNaturalistZoneAndPair(
                TestEcologyIdentifiers.Naturalists.Patrick.name, TestZoneIdentifiers.Zone.Box1.id,
                EcologyFixtureRefs.HONEY_BEE, EcologyFixtureRefs.BORAGE, PageRequest.of(0, 1, 3));
        Page<Sighting> second = repository().getByNaturalistZoneAndPair(
                TestEcologyIdentifiers.Naturalists.Patrick.name, TestZoneIdentifiers.Zone.Box1.id,
                EcologyFixtureRefs.HONEY_BEE, EcologyFixtureRefs.BORAGE, PageRequest.of(1, 1));

        assertThat(first.content()).extracting(Sighting::id)
                .containsExactly(TestEcologyIdentifiers.Sightings.BoxVisitAndPollen.id);
        assertThat(first.pagesAheadKnown()).isEqualTo(1);
        assertThat(second.content()).extracting(Sighting::id)
                .containsExactly(TestEcologyIdentifiers.Sightings.BoxNectar.id);
        assertThat(second.hasNext()).isFalse();
    }

    /** Two participants of one sighting with no interaction between them are not a pair; nor is another's sighting. */
    @Test
    default void getByNaturalistZoneAndPair_noInteractionBetweenThem_returnsEmptyPage() {
        assertThat(repository().getByNaturalistZoneAndPair(
                TestEcologyIdentifiers.Naturalists.Patrick.name, TestZoneIdentifiers.Zone.Box1.id,
                EcologyFixtureRefs.HONEY_BEE, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, PageRequest.first(10))
                .isEmpty()).isTrue();
        assertThat(repository().getByNaturalistZoneAndPair(
                TestEcologyIdentifiers.Naturalists.Delia.name, TestZoneIdentifiers.Zone.Box1.id,
                EcologyFixtureRefs.HONEY_BEE, EcologyFixtureRefs.BORAGE, PageRequest.first(10)).content())
                .extracting(Sighting::id).containsExactly(TestEcologyIdentifiers.Sightings.DeliaBoxNectar.id);
    }

    @Test
    default void getByNaturalistZoneAndPair_oneRefTwice_refused() {
        assertThatThrownBy(() -> repository().getByNaturalistZoneAndPair(
                TestEcologyIdentifiers.Naturalists.Patrick.name, TestZoneIdentifiers.Zone.Box1.id,
                EcologyFixtureRefs.HONEY_BEE, EcologyFixtureRefs.HONEY_BEE, PageRequest.first(1)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("pairDistinct");
    }

    @Test
    default void getByNaturalistZoneAndPair_nullArguments_refused() {
        assertThatThrownBy(() -> repository().getByNaturalistZoneAndPair(null, TestZoneIdentifiers.Zone.Box1.id,
                EcologyFixtureRefs.HONEY_BEE, EcologyFixtureRefs.BORAGE, PageRequest.first(1)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("observedBy");
        assertThatThrownBy(() -> repository().getByNaturalistZoneAndPair(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null,
                EcologyFixtureRefs.HONEY_BEE, EcologyFixtureRefs.BORAGE, PageRequest.first(1)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("zone");
        assertThatThrownBy(() -> repository().getByNaturalistZoneAndPair(
                TestEcologyIdentifiers.Naturalists.Patrick.name, TestZoneIdentifiers.Zone.Box1.id,
                null, EcologyFixtureRefs.BORAGE, PageRequest.first(1)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("first");
        assertThatThrownBy(() -> repository().getByNaturalistZoneAndPair(
                TestEcologyIdentifiers.Naturalists.Patrick.name, TestZoneIdentifiers.Zone.Box1.id,
                EcologyFixtureRefs.HONEY_BEE, null, PageRequest.first(1)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("second");
        assertThatThrownBy(() -> repository().getByNaturalistZoneAndPair(
                TestEcologyIdentifiers.Naturalists.Patrick.name, TestZoneIdentifiers.Zone.Box1.id,
                EcologyFixtureRefs.HONEY_BEE, EcologyFixtureRefs.BORAGE, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("request");
    }

    // =========================================================================
    // getByNaturalistAndIds
    // =========================================================================

    @Test
    default void getByNaturalistAndIds_nullNaturalist() {
        assertThatThrownBy(() -> repository().getByNaturalistAndIds(null, Set.of()))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("observedBy");
    }

    @Test
    default void getByNaturalistAndIds_nullIds() {
        assertThatThrownBy(() -> repository().getByNaturalistAndIds(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("ids");
    }

    @Test
    default void getByNaturalistAndIds_noIds_returnsEmpty() {
        assertThat(repository().getByNaturalistAndIds(TestEcologyIdentifiers.Naturalists.Patrick.name, Set.of()))
                .isEmpty();
    }

    /** Patrick asks for his two sightings, Delia's, and one that does not exist: he gets his own two, in one read. */
    @Test
    default void getByNaturalistAndIds_returnsOnlyTheOwnersEntriesAmongTheIds() {
        List<Sighting> result = repository().getByNaturalistAndIds(TestEcologyIdentifiers.Naturalists.Patrick.name,
                Set.of(TestEcologyIdentifiers.Sightings.BeeOnBorage.id,
                        TestEcologyIdentifiers.Sightings.PipevineLarvae.id,
                        TestEcologyIdentifiers.Sightings.SchoolVisitBee.id,
                        TestEcologyIdentifiers.NotFound.sighting));

        assertThat(result).extracting(Sighting::id).containsExactlyInAnyOrder(
                TestEcologyIdentifiers.Sightings.BeeOnBorage.id,
                TestEcologyIdentifiers.Sightings.PipevineLarvae.id);
    }

    // =========================================================================
    // delete
    // =========================================================================

    @Test
    default void delete_nullId() {
        assertThatThrownBy(() -> repository().delete(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("id");
    }

    @Test
    default void delete_unknownId_isANoOp() {
        long before = source().entityStream().count();

        assertThatCode(() -> repository().delete(notFoundName())).doesNotThrowAnyException();

        assertThat(source().entityStream().count()).isEqualTo(before);
    }

    @Test
    default void delete_sightingWithoutPhotos_removesIt() {
        repository().delete(TestEcologyIdentifiers.Sightings.BeeOnBorage.id);

        assertThat(repository().getByName(TestEcologyIdentifiers.Sightings.BeeOnBorage.id)).isEmpty();
        assertThat(repository().getByName(TestEcologyIdentifiers.Sightings.PipevineLarvae.id)).isPresent();
    }

    @Test
    default void delete_sightingWithAPhotoRow_throwsForeignKeyConstraintException() {
        assertThatThrownBy(() -> repository().delete(TestEcologyIdentifiers.Sightings.PipevineLarvae.id))
                .isInstanceOf(ForeignKeyConstraintException.class);

        assertThat(repository().getByName(TestEcologyIdentifiers.Sightings.PipevineLarvae.id)).isPresent();
    }

    @Test
    default void delete_sightingOnceItsPhotosAreDeleted_removesIt() {
        deletePhotos(Set.of(
                TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.First.id,
                TestEcologyIdentifiers.Sightings.PipevineLarvae.Photos.Second.id));

        repository().delete(TestEcologyIdentifiers.Sightings.PipevineLarvae.id);

        assertThat(repository().getByName(TestEcologyIdentifiers.Sightings.PipevineLarvae.id)).isEmpty();
    }

    /**
     * Every story, read from wherever this adapter keeps them. The default reads the in-memory story source; an
     * adapter with its own storage overrides it to read through its story repository.
     */
    default List<Story> allStories() {
        return db.getNamed(EcologyStoryTestEntitySource.class).entityStream().toList();
    }

    /** A story's links are hard references: deleting a sighting takes it out of every story that links it. */
    @Test
    default void delete_sightingLinkedByAStory_removesTheLinkAndLeavesTheStoryIntact() {
        SightingId linked = TestEcologyIdentifiers.Sightings.BeeOnBorage.id;
        Story before = allStories().stream()
                .filter(story -> story.id().equals(TestEcologyIdentifiers.Stories.BorageAfternoon.id))
                .findFirst().orElseThrow();
        assertThat(before.sightings()).contains(linked);

        repository().delete(linked);

        assertThat(allStories()).noneMatch(story -> story.sightings().contains(linked));
        Story after = allStories().stream()
                .filter(story -> story.id().equals(before.id()))
                .findFirst().orElseThrow();
        assertThat(after).isEqualTo(before.withoutSighting(linked));
    }
}
