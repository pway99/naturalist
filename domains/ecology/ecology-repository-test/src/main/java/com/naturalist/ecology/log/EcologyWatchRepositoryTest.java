package com.naturalist.ecology.log;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.WatchId;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observation.GridCell;
import com.naturalist.zone.ZoneName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link LogRepository.WatchRepository}: the inherited {@link EntityRepositoryTest}
 * cases (ADR-002), plus the owner-scoped reads and the delete.
 */
interface EcologyWatchRepositoryTest extends EntityRepositoryTest<WatchId, Watch> {

    @Override
    LogRepository.WatchRepository repository();

    @Override
    default TestEntitySource<WatchId, Watch> source() {
        return db.getNamed(EcologyWatchTestEntitySource.class);
    }

    @Override
    default WatchId notFoundName() {
        return TestEcologyIdentifiers.NotFound.watch;
    }

    @Override
    default List<WatchId> knownEntityNames() {
        return List.of(
                TestEcologyIdentifiers.Watches.BorageBees.id,
                TestEcologyIdentifiers.Watches.PipevineEmpty.id);
    }

    @Override
    default Watch newEntity() {
        return new Watch(
                WatchId.create(),
                TestEcologyIdentifiers.Naturalists.Patrick.name,
                new Participant(EcologyFixtureRefs.BORAGE, null, null),
                Instant.parse("2026-04-20T12:00:00Z"),
                Duration.ofMinutes(5),
                List.of(),
                null,
                null,
                null,
                null);
    }

    @Override
    default Watch ghostEntity() {
        return newEntity().withNotes("a watch nobody stored");
    }

    @Override
    default Watch modifiedEntity(Watch original) {
        return new Watch(
                original.id(),
                original.observedBy(),
                new Participant(EcologyFixtureRefs.WHITE_CLOVER, null, null),
                Instant.parse("2026-04-21T09:30:00Z"),
                Duration.ofMinutes(30),
                List.of(new Watch.Found(EcologyFixtureRefs.HONEY_BEE, InteractionKind.POLLEN_FROM, 9)),
                ZoneName.of("box-1"),
                null,
                GridCell.of(1092, -2945),
                "changed");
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
        List<Watch> all = repository().getByNaturalistOlderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 100);
        List<Watch> two = repository().getByNaturalistOlderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 2);

        assertThat(all).hasSizeGreaterThanOrEqualTo(2)
                .isSortedAccordingTo(Comparator.comparing(Watch::startedOn).reversed());
        assertThat(two).containsExactlyElementsOf(all.subList(0, 2));
    }

    @Test
    default void getByNaturalistOlderThan_cursor_returnsOnlyWhatComesAfterIt() {
        List<Watch> all = repository().getByNaturalistOlderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 100);
        Watch first = all.get(0);

        List<Watch> rest = repository().getByNaturalistOlderThan(TestEcologyIdentifiers.Naturalists.Patrick.name,
                new LogCursor(first.startedOn(), NamedValues.value(first.id())), 100);

        assertThat(rest).containsExactlyElementsOf(all.subList(1, all.size()));
    }

    /** Entries of one instant keep a stable order (by id), so a cursor between two of them skips neither. */
    @Test
    default void getByNaturalistOlderThan_entriesAtOneInstant_areOrderedById_andACursorBetweenThemSkipsNeither() {
        Watch one = newEntity();
        Watch two = newEntity();
        repository().insert(one);
        repository().insert(two);
        List<Watch> all = repository().getByNaturalistOlderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 100);
        int tied = IntStream.range(0, all.size())
                .filter(index -> all.get(index).startedOn().equals(one.startedOn()))
                .findFirst().orElseThrow();

        assertThat(all.get(tied + 1).startedOn()).isEqualTo(one.startedOn());
        assertThat(NamedValues.value(all.get(tied).id()).toString()).isLessThan(NamedValues.value(all.get(tied + 1).id()).toString());
        assertThat(repository().getByNaturalistOlderThan(TestEcologyIdentifiers.Naturalists.Patrick.name,
                new LogCursor(all.get(tied).startedOn(), NamedValues.value(all.get(tied).id())), 100))
                .containsExactlyElementsOf(all.subList(tied + 1, all.size()));
        assertThat(repository().getByNaturalistOlderThan(TestEcologyIdentifiers.Naturalists.Patrick.name,
                new LogCursor(all.get(tied + 1).startedOn(), NamedValues.value(all.get(tied + 1).id())), 100))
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
    default void getByNaturalist_naturalistWithNoWatches_returnsEmptyPage() {
        Page<Watch> page = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.NotFound.name, PageRequest.first(5));

        assertThat(page.isEmpty()).isTrue();
        assertThat(page.hasNext()).isFalse();
    }

    @Test
    default void getByNaturalist_returnsOnlyThatNaturalistsWatches() {
        Page<Watch> page = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Delia.name, PageRequest.first(10));

        assertThat(page.content()).extracting(Watch::id)
                .containsExactly(TestEcologyIdentifiers.Watches.SchoolBorage.id);
    }

    /** Newest first, one watch a page: the second page is the second newest. */
    @Test
    default void getByNaturalist_pagesNewestFirst() {
        Page<Watch> first = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(0, 1));
        Page<Watch> second = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(1, 1));
        Page<Watch> third = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(2, 1));
        Page<Watch> beyond = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(3, 1));

        assertThat(first.content()).extracting(Watch::id)
                .containsExactly(TestEcologyIdentifiers.Watches.PipevineEggs.id);
        assertThat(first.hasNext()).isTrue();
        assertThat(second.content()).extracting(Watch::id)
                .containsExactly(TestEcologyIdentifiers.Watches.PipevineEmpty.id);
        assertThat(second.hasNext()).isTrue();
        assertThat(third.content()).extracting(Watch::id)
                .containsExactly(TestEcologyIdentifiers.Watches.BorageBees.id);
        assertThat(third.hasNext()).isFalse();
        assertThat(beyond.isEmpty()).isTrue();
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

    /** A subject that was the target matches, and Delia's borage watch is not returned to Patrick. */
    @Test
    default void getByNaturalistAndParticipants_matchesTheTargetOfTheOwnersWatches() {
        List<Watch> result = repository().getByNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name, Set.of(EcologyFixtureRefs.BORAGE));

        assertThat(result).extracting(Watch::id)
                .containsExactly(TestEcologyIdentifiers.Watches.BorageBees.id);
    }

    /** A subject that only came to the target matches too, among the owner's watches only. */
    @Test
    default void getByNaturalistAndParticipants_matchesAFoundVisitor() {
        List<Watch> result = repository().getByNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name, Set.of(EcologyFixtureRefs.HONEY_BEE));

        assertThat(result).extracting(Watch::id)
                .containsExactly(TestEcologyIdentifiers.Watches.BorageBees.id);
    }

    /** An empty watch of the pipevine is still a watch of it. */
    @Test
    default void getByNaturalistAndParticipants_anyOfTheSubjectsMatches() {
        List<Watch> result = repository().getByNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name,
                Set.of(EcologyFixtureRefs.CALIFORNIA_PIPEVINE, EcologyFixtureRefs.HONEY_BEE));

        assertThat(result).extracting(Watch::id).containsExactlyInAnyOrder(
                TestEcologyIdentifiers.Watches.BorageBees.id,
                TestEcologyIdentifiers.Watches.PipevineEmpty.id,
                TestEcologyIdentifiers.Watches.PipevineEggs.id);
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

    /** Patrick asks for two of his watches, Delia's, and one that does not exist: he gets his own two, in one read. */
    @Test
    default void getByNaturalistAndIds_returnsOnlyTheOwnersEntriesAmongTheIds() {
        List<Watch> result = repository().getByNaturalistAndIds(TestEcologyIdentifiers.Naturalists.Patrick.name,
                Set.of(TestEcologyIdentifiers.Watches.BorageBees.id,
                        TestEcologyIdentifiers.Watches.PipevineEmpty.id,
                        TestEcologyIdentifiers.Watches.SchoolBorage.id,
                        TestEcologyIdentifiers.NotFound.watch));

        assertThat(result).extracting(Watch::id).containsExactlyInAnyOrder(
                TestEcologyIdentifiers.Watches.BorageBees.id,
                TestEcologyIdentifiers.Watches.PipevineEmpty.id);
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
    default void delete_knownId_removesOnlyThatWatch() {
        repository().delete(TestEcologyIdentifiers.Watches.PipevineEmpty.id);

        assertThat(repository().getByName(TestEcologyIdentifiers.Watches.PipevineEmpty.id)).isEmpty();
        assertThat(repository().getByName(TestEcologyIdentifiers.Watches.BorageBees.id)).isPresent();
    }

    /**
     * Every story, read from wherever this adapter keeps them. The default reads the in-memory story source; an
     * adapter with its own storage overrides it to read through its story repository.
     */
    default List<Story> allStories() {
        return db.getNamed(EcologyStoryTestEntitySource.class).entityStream().toList();
    }

    /** A story's links are hard references: deleting a watch takes it out of every story that links it. */
    @Test
    default void delete_watchLinkedByAStory_removesTheLinkAndLeavesTheStoryIntact() {
        WatchId linked = TestEcologyIdentifiers.Watches.PipevineEmpty.id;
        Story before = allStories().stream()
                .filter(story -> story.id().equals(TestEcologyIdentifiers.Stories.BorageAfternoon.id))
                .findFirst().orElseThrow();
        assertThat(before.watches()).contains(linked);

        repository().delete(linked);

        assertThat(allStories()).noneMatch(story -> story.watches().contains(linked));
        Story after = allStories().stream()
                .filter(story -> story.id().equals(before.id()))
                .findFirst().orElseThrow();
        assertThat(after).isEqualTo(before.withoutWatch(linked));
    }
}
