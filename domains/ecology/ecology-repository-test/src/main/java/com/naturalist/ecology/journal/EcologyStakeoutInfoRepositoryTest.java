package com.naturalist.ecology.journal;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observation.GridCell;
import com.naturalist.zone.TestZoneIdentifiers;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link JournalRepository.StakeoutInfoRepository}: the inherited {@link EntityRepositoryTest}
 * cases (ADR-002), plus the owner-scoped reads (a participant matches the target or a find) and the delete, which
 * a find of the stakeout still refuses.
 */
interface EcologyStakeoutInfoRepositoryTest extends EntityRepositoryTest<StakeoutId, StakeoutInfo> {

    @Override
    JournalRepository.StakeoutInfoRepository repository();

    @Override
    default TestEntitySource<StakeoutId, StakeoutInfo> source() {
        return db.getNamed(EcologyStakeoutInfoTestEntitySource.class);
    }

    @Override
    default StakeoutId notFoundName() {
        return TestEcologyIdentifiers.NotFound.stakeout;
    }

    @Override
    default List<StakeoutId> knownEntityNames() {
        return List.of(
                TestEcologyIdentifiers.Stakeouts.BorageBees.id,
                TestEcologyIdentifiers.Stakeouts.PipevineEmpty.id);
    }

    @Override
    default StakeoutInfo newEntity() {
        return new StakeoutInfo(
                StakeoutId.create(),
                TestEcologyIdentifiers.Naturalists.Patrick.name,
                new StakeoutTarget.OfOrganism(new Participant(EcologyFixtureRefs.BORAGE, null, null)),
                Instant.parse("2026-04-20T12:00:00Z"),
                Duration.ofMinutes(5),
                null,
                null,
                null,
                null);
    }

    @Override
    default StakeoutInfo ghostEntity() {
        return newEntity().withNotes("a stakeout nobody stored");
    }

    @Override
    default StakeoutInfo modifiedEntity(StakeoutInfo original) {
        return new StakeoutInfo(
                original.id(),
                original.observedBy(),
                new StakeoutTarget.OfOrganism(new Participant(EcologyFixtureRefs.WHITE_CLOVER, null, null)),
                Instant.parse("2026-04-21T09:30:00Z"),
                Duration.ofMinutes(30),
                TestZoneIdentifiers.Zone.Box1.id,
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
        List<StakeoutInfo> all = repository().getByNaturalistOlderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 100);
        List<StakeoutInfo> two = repository().getByNaturalistOlderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 2);

        assertThat(all).hasSizeGreaterThanOrEqualTo(2)
                .isSortedAccordingTo(Comparator.comparing(StakeoutInfo::startedOn).reversed());
        assertThat(two).containsExactlyElementsOf(all.subList(0, 2));
    }

    @Test
    default void getByNaturalistOlderThan_cursor_returnsOnlyWhatComesAfterIt() {
        List<StakeoutInfo> all = repository().getByNaturalistOlderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 100);
        StakeoutInfo first = all.get(0);

        List<StakeoutInfo> rest = repository().getByNaturalistOlderThan(TestEcologyIdentifiers.Naturalists.Patrick.name,
                new JournalCursor(first.startedOn(), NamedValues.value(first.id())), 100);

        assertThat(rest).containsExactlyElementsOf(all.subList(1, all.size()));
    }

    /** Entries of one instant keep a stable order (by id), so a cursor between two of them skips neither. */
    @Test
    default void getByNaturalistOlderThan_entriesAtOneInstant_areOrderedById_andACursorBetweenThemSkipsNeither() {
        StakeoutInfo one = newEntity();
        StakeoutInfo two = newEntity();
        repository().insert(one);
        repository().insert(two);
        List<StakeoutInfo> all = repository().getByNaturalistOlderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 100);
        int tied = IntStream.range(0, all.size())
                .filter(index -> all.get(index).startedOn().equals(one.startedOn()))
                .findFirst().orElseThrow();

        assertThat(all.get(tied + 1).startedOn()).isEqualTo(one.startedOn());
        assertThat(NamedValues.value(all.get(tied).id()).toString()).isLessThan(NamedValues.value(all.get(tied + 1).id()).toString());
        assertThat(repository().getByNaturalistOlderThan(TestEcologyIdentifiers.Naturalists.Patrick.name,
                new JournalCursor(all.get(tied).startedOn(), NamedValues.value(all.get(tied).id())), 100))
                .containsExactlyElementsOf(all.subList(tied + 1, all.size()));
        assertThat(repository().getByNaturalistOlderThan(TestEcologyIdentifiers.Naturalists.Patrick.name,
                new JournalCursor(all.get(tied + 1).startedOn(), NamedValues.value(all.get(tied + 1).id())), 100))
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
    default void getByNaturalist_naturalistWithNoStakeouts_returnsEmptyPage() {
        Page<StakeoutInfo> page = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.NotFound.name, PageRequest.first(5));

        assertThat(page.isEmpty()).isTrue();
        assertThat(page.hasNext()).isFalse();
    }

    @Test
    default void getByNaturalist_returnsOnlyThatNaturalistsStakeouts() {
        Page<StakeoutInfo> page = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Delia.name, PageRequest.first(10));

        assertThat(page.content()).extracting(StakeoutInfo::id)
                .containsExactly(TestEcologyIdentifiers.Stakeouts.SchoolBorage.id);
    }

    /** Newest first, one stakeout a page: the second page is the second newest. */
    @Test
    default void getByNaturalist_pagesNewestFirst() {
        Page<StakeoutInfo> first = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(0, 1));
        Page<StakeoutInfo> second = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(1, 1));
        Page<StakeoutInfo> third = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(2, 1));
        Page<StakeoutInfo> beyond = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(3, 1));

        assertThat(first.content()).extracting(StakeoutInfo::id)
                .containsExactly(TestEcologyIdentifiers.Stakeouts.PipevineEggs.id);
        assertThat(first.hasNext()).isTrue();
        assertThat(second.content()).extracting(StakeoutInfo::id)
                .containsExactly(TestEcologyIdentifiers.Stakeouts.PipevineEmpty.id);
        assertThat(second.hasNext()).isTrue();
        assertThat(third.content()).extracting(StakeoutInfo::id)
                .containsExactly(TestEcologyIdentifiers.Stakeouts.BorageBees.id);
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

    /** A subject that was the target matches, and Delia's borage stakeout is not returned to Patrick. */
    @Test
    default void getByNaturalistAndParticipants_matchesTheTargetOfTheOwnersStakeouts() {
        List<StakeoutInfo> result = repository().getByNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name, Set.of(EcologyFixtureRefs.BORAGE));

        assertThat(result).extracting(StakeoutInfo::id)
                .containsExactly(TestEcologyIdentifiers.Stakeouts.BorageBees.id);
    }

    /** A subject that only came to the target matches too, among the owner's stakeouts only. */
    @Test
    default void getByNaturalistAndParticipants_matchesAFoundVisitor() {
        List<StakeoutInfo> result = repository().getByNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name, Set.of(EcologyFixtureRefs.HONEY_BEE));

        assertThat(result).extracting(StakeoutInfo::id)
                .containsExactly(TestEcologyIdentifiers.Stakeouts.BorageBees.id);
    }

    /** An empty stakeout of the pipevine is still a stakeout of it. */
    @Test
    default void getByNaturalistAndParticipants_anyOfTheSubjectsMatches() {
        List<StakeoutInfo> result = repository().getByNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name,
                Set.of(EcologyFixtureRefs.CALIFORNIA_PIPEVINE, EcologyFixtureRefs.HONEY_BEE));

        assertThat(result).extracting(StakeoutInfo::id).containsExactlyInAnyOrder(
                TestEcologyIdentifiers.Stakeouts.BorageBees.id,
                TestEcologyIdentifiers.Stakeouts.PipevineEmpty.id,
                TestEcologyIdentifiers.Stakeouts.PipevineEggs.id);
    }

    // =========================================================================
    // zone stakeouts
    // =========================================================================

    private static StakeoutInfo zoneEntity() {
        return StakeoutInfo.ofZone(TestEcologyIdentifiers.Naturalists.Patrick.name,
                Instant.parse("2026-04-22T12:00:00Z"), Duration.ofMinutes(10), TestZoneIdentifiers.Zone.Box1.id,
                null, "under the oak");
    }

    @Test
    default void insert_aZoneStakeout_readsBackEqual() {
        StakeoutInfo stakeout = zoneEntity();

        repository().insert(stakeout);

        assertThat(repository().getByName(stakeout.id())).contains(stakeout);
    }

    /** An organism named in a zone stakeout was seen there, so the stakeout is one of its entries. */
    @Test
    default void getByNaturalistAndParticipants_matchesAnOrganismSpottedInAZoneStakeout() {
        StakeoutInfo stakeout = zoneEntity();
        repository().insert(stakeout);
        insertFind(StakeoutFind.spotted(stakeout.id(), EcologyFixtureRefs.WHITE_CLOVER, null, null, null));

        assertThat(repository().getByNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name, Set.of(EcologyFixtureRefs.WHITE_CLOVER)))
                .containsExactly(stakeout);
    }

    /** A find in words names no organism, and the zone is not one, so the stakeout matches no subject. */
    @Test
    default void getByNaturalistAndParticipants_aZoneStakeoutThatDidNotSpotIt_isLeftOut() {
        StakeoutInfo stakeout = zoneEntity();
        repository().insert(stakeout);
        insertFind(StakeoutFind.spotted(stakeout.id(), null, "white clover", null, null));

        assertThat(repository().getByNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name, Set.of(EcologyFixtureRefs.WHITE_CLOVER))).isEmpty();
    }

    /**
     * Stores a find where this adapter keeps them. The default inserts into the in-memory find source; an adapter with
     * its own storage overrides it to insert through its find repository.
     */
    default void insertFind(StakeoutFind find) {
        db.getNamed(EcologyStakeoutFindTestEntitySource.class).insert(find);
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

    /** Patrick asks for two of his stakeouts, Delia's, and one that does not exist: he gets his own two, in one read. */
    @Test
    default void getByNaturalistAndIds_returnsOnlyTheOwnersEntriesAmongTheIds() {
        List<StakeoutInfo> result = repository().getByNaturalistAndIds(TestEcologyIdentifiers.Naturalists.Patrick.name,
                Set.of(TestEcologyIdentifiers.Stakeouts.BorageBees.id,
                        TestEcologyIdentifiers.Stakeouts.PipevineEmpty.id,
                        TestEcologyIdentifiers.Stakeouts.SchoolBorage.id,
                        TestEcologyIdentifiers.NotFound.stakeout));

        assertThat(result).extracting(StakeoutInfo::id).containsExactlyInAnyOrder(
                TestEcologyIdentifiers.Stakeouts.BorageBees.id,
                TestEcologyIdentifiers.Stakeouts.PipevineEmpty.id);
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
    default void delete_knownId_removesOnlyThatStakeout() {
        repository().delete(TestEcologyIdentifiers.Stakeouts.PipevineEmpty.id);

        assertThat(repository().getByName(TestEcologyIdentifiers.Stakeouts.PipevineEmpty.id)).isEmpty();
        assertThat(repository().getByName(TestEcologyIdentifiers.Stakeouts.BorageBees.id)).isPresent();
    }

    @Test
    default void delete_stakeoutWithAFind_throwsForeignKeyConstraintException() {
        assertThatThrownBy(() -> repository().delete(TestEcologyIdentifiers.Stakeouts.BorageBees.id))
                .isInstanceOf(ForeignKeyConstraintException.class);

        assertThat(repository().getByName(TestEcologyIdentifiers.Stakeouts.BorageBees.id)).isPresent();
    }

    @Test
    default void delete_stakeoutOnceItsFindsAreDeleted_removesIt() {
        deleteFinds(TestEcologyIdentifiers.Stakeouts.BorageBees.id);

        repository().delete(TestEcologyIdentifiers.Stakeouts.BorageBees.id);

        assertThat(repository().getByName(TestEcologyIdentifiers.Stakeouts.BorageBees.id)).isEmpty();
    }

    /**
     * Deletes the stakeout's finds from wherever this adapter keeps them. The default deletes from the in-memory find
     * source; an adapter with its own storage overrides it to delete through its find repository.
     */
    default void deleteFinds(StakeoutId stakeout) {
        EcologyStakeoutFindTestEntitySource finds = db.getNamed(EcologyStakeoutFindTestEntitySource.class);
        finds.delete(finds.entityStream()
                .filter(find -> stakeout.equals(find.stakeoutId()))
                .map(StakeoutFind::id)
                .collect(Collectors.toSet()));
    }

    /**
     * Every story, read from wherever this adapter keeps them. The default reads the in-memory story source; an
     * adapter with its own storage overrides it to read through its story repository.
     */
    default List<Story> allStories() {
        return db.getNamed(EcologyStoryTestEntitySource.class).entityStream().toList();
    }

    /** A story's links are hard references: deleting a stakeout takes it out of every story that links it. */
    @Test
    default void delete_stakeoutLinkedByAStory_removesTheLinkAndLeavesTheStoryIntact() {
        StakeoutId linked = TestEcologyIdentifiers.Stakeouts.PipevineEmpty.id;
        Story before = allStories().stream()
                .filter(story -> story.id().equals(TestEcologyIdentifiers.Stories.BorageAfternoon.id))
                .findFirst().orElseThrow();
        assertThat(before.stakeouts()).contains(linked);

        repository().delete(linked);

        assertThat(allStories()).noneMatch(story -> story.stakeouts().contains(linked));
        Story after = allStories().stream()
                .filter(story -> story.id().equals(before.id()))
                .findFirst().orElseThrow();
        assertThat(after).isEqualTo(before.withoutStakeout(linked));
    }
}
