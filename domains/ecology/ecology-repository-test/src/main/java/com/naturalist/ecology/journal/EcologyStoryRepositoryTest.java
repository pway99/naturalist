package com.naturalist.ecology.journal;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.exception.ForeignKeyConstraintException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link JournalRepository.StoryRepository}: the inherited {@link EntityRepositoryTest}
 * cases (ADR-002), plus the owner-scoped read, the reads by linked entry and the delete.
 */
interface EcologyStoryRepositoryTest extends EntityRepositoryTest<StoryId, Story> {

    @Override
    JournalRepository.StoryRepository repository();

    @Override
    default TestEntitySource<StoryId, Story> source() {
        return db.getNamed(EcologyStoryTestEntitySource.class);
    }

    @Override
    default StoryId notFoundName() {
        return TestEcologyIdentifiers.NotFound.story;
    }

    @Override
    default List<StoryId> knownEntityNames() {
        return List.of(
                TestEcologyIdentifiers.Stories.BorageAfternoon.id,
                TestEcologyIdentifiers.Stories.PipevineWeek.id);
    }

    @Override
    default Story newEntity() {
        return new Story(
                StoryId.create(),
                TestEcologyIdentifiers.Naturalists.Patrick.name,
                "A new story",
                "Synthetic test entry.",
                List.of(),
                List.of(),
                Instant.parse("2026-04-20T12:00:00Z"));
    }

    @Override
    default Story ghostEntity() {
        return newEntity().withTitle("A story nobody stored");
    }

    @Override
    default Story modifiedEntity(Story original) {
        return new Story(
                original.id(),
                original.writtenBy(),
                "A changed title",
                "A changed body.",
                List.of(TestEcologyIdentifiers.Sightings.EggLaying.id),
                List.of(TestEcologyIdentifiers.Stakeouts.PipevineEggs.id),
                Instant.parse("2026-04-21T09:30:00Z"));
    }

    // =========================================================================
    // getByNaturalistOlderThan
    // =========================================================================

    @Test
    default void getByNaturalistOlderThan_nullNaturalist() {
        assertThatThrownBy(() -> repository().getByNaturalistOlderThan(null, null, 5))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("writtenBy");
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
        List<Story> all = repository().getByNaturalistOlderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 100);
        List<Story> two = repository().getByNaturalistOlderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 2);

        assertThat(all).hasSizeGreaterThanOrEqualTo(2)
                .isSortedAccordingTo(Comparator.comparing(Story::writtenOn).reversed());
        assertThat(two).containsExactlyElementsOf(all.subList(0, 2));
    }

    @Test
    default void getByNaturalistOlderThan_cursor_returnsOnlyWhatComesAfterIt() {
        List<Story> all = repository().getByNaturalistOlderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 100);
        Story first = all.get(0);

        List<Story> rest = repository().getByNaturalistOlderThan(TestEcologyIdentifiers.Naturalists.Patrick.name,
                new JournalCursor(first.writtenOn(), NamedValues.value(first.id())), 100);

        assertThat(rest).containsExactlyElementsOf(all.subList(1, all.size()));
    }

    /** Entries of one instant keep a stable order (by id), so a cursor between two of them skips neither. */
    @Test
    default void getByNaturalistOlderThan_entriesAtOneInstant_areOrderedById_andACursorBetweenThemSkipsNeither() {
        Story one = newEntity();
        Story two = newEntity();
        repository().insert(one);
        repository().insert(two);
        List<Story> all = repository().getByNaturalistOlderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 100);
        int tied = IntStream.range(0, all.size())
                .filter(index -> all.get(index).writtenOn().equals(one.writtenOn()))
                .findFirst().orElseThrow();

        assertThat(all.get(tied + 1).writtenOn()).isEqualTo(one.writtenOn());
        assertThat(NamedValues.value(all.get(tied).id()).toString()).isLessThan(NamedValues.value(all.get(tied + 1).id()).toString());
        assertThat(repository().getByNaturalistOlderThan(TestEcologyIdentifiers.Naturalists.Patrick.name,
                new JournalCursor(all.get(tied).writtenOn(), NamedValues.value(all.get(tied).id())), 100))
                .containsExactlyElementsOf(all.subList(tied + 1, all.size()));
        assertThat(repository().getByNaturalistOlderThan(TestEcologyIdentifiers.Naturalists.Patrick.name,
                new JournalCursor(all.get(tied + 1).writtenOn(), NamedValues.value(all.get(tied + 1).id())), 100))
                .containsExactlyElementsOf(all.subList(tied + 2, all.size()));
    }

    // =========================================================================
    // getByNaturalist
    // =========================================================================

    @Test
    default void getByNaturalist_nullNaturalist() {
        assertThatThrownBy(() -> repository().getByNaturalist(null, PageRequest.first(1)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("writtenBy");
    }

    @Test
    default void getByNaturalist_nullRequest() {
        assertThatThrownBy(() -> repository().getByNaturalist(TestEcologyIdentifiers.Naturalists.Patrick.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("request");
    }

    @Test
    default void getByNaturalist_naturalistWithNoStories_returnsEmptyPage() {
        Page<Story> page = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.NotFound.name, PageRequest.first(5));

        assertThat(page.isEmpty()).isTrue();
        assertThat(page.hasNext()).isFalse();
    }

    @Test
    default void getByNaturalist_returnsOnlyThatNaturalistsStories() {
        Page<Story> page = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Delia.name, PageRequest.first(10));

        assertThat(page.content()).extracting(Story::id)
                .containsExactly(TestEcologyIdentifiers.Stories.SchoolVisit.id);
    }

    /** Newest first, one story a page: the second page is the older one. */
    @Test
    default void getByNaturalist_pagesNewestFirst() {
        Page<Story> first = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(0, 1));
        Page<Story> second = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(1, 1));
        Page<Story> beyond = repository().getByNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(2, 1));

        assertThat(first.content()).extracting(Story::id)
                .containsExactly(TestEcologyIdentifiers.Stories.BorageAfternoon.id);
        assertThat(first.hasNext()).isTrue();
        assertThat(second.content()).extracting(Story::id)
                .containsExactly(TestEcologyIdentifiers.Stories.PipevineWeek.id);
        assertThat(second.hasNext()).isFalse();
        assertThat(beyond.isEmpty()).isTrue();
    }

    // =========================================================================
    // getBySighting
    // =========================================================================

    @Test
    default void getBySighting_nullSighting() {
        assertThatThrownBy(() -> repository().getBySighting(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("sighting");
    }

    @Test
    default void getBySighting_unlinkedSighting_returnsEmpty() {
        assertThat(repository().getBySighting(TestEcologyIdentifiers.NotFound.sighting)).isEmpty();
    }

    @Test
    default void getBySighting_returnsTheStoriesThatLinkIt() {
        List<Story> result = repository().getBySighting(TestEcologyIdentifiers.Sightings.PipevineLarvae.id);

        assertThat(result).extracting(Story::id)
                .containsExactly(TestEcologyIdentifiers.Stories.PipevineWeek.id);
    }

    // =========================================================================
    // getByStakeout
    // =========================================================================

    @Test
    default void getByStakeout_nullStakeout() {
        assertThatThrownBy(() -> repository().getByStakeout(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("stakeout");
    }

    @Test
    default void getByStakeout_unlinkedStakeout_returnsEmpty() {
        assertThat(repository().getByStakeout(TestEcologyIdentifiers.NotFound.stakeout)).isEmpty();
    }

    @Test
    default void getByStakeout_returnsTheStoriesThatLinkIt() {
        StakeoutId stakeout = TestEcologyIdentifiers.Stakeouts.PipevineEmpty.id;

        assertThat(repository().getByStakeout(stakeout)).extracting(Story::id)
                .containsExactly(TestEcologyIdentifiers.Stories.BorageAfternoon.id);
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
    default void delete_knownId_removesOnlyThatStory() {
        repository().delete(TestEcologyIdentifiers.Stories.PipevineWeek.id);

        assertThat(repository().getByName(TestEcologyIdentifiers.Stories.PipevineWeek.id)).isEmpty();
        assertThat(repository().getByName(TestEcologyIdentifiers.Stories.BorageAfternoon.id)).isPresent();
        SightingId stillLinked = TestEcologyIdentifiers.Sightings.BeeOnBorage.id;
        assertThat(repository().getBySighting(stillLinked)).hasSize(1);
    }

    // =========================================================================
    // links are hard references
    // =========================================================================

    @Test
    default void insert_storyLinkingAnUnknownSighting_throwsForeignKeyConstraintException() {
        Story story = newEntity().withSightings(List.of(TestEcologyIdentifiers.NotFound.sighting));

        assertThatThrownBy(() -> repository().insert(story)).isInstanceOf(ForeignKeyConstraintException.class);
        assertThat(repository().getByName(story.id())).isEmpty();
    }

    @Test
    default void insert_storyLinkingAnUnknownStakeout_throwsForeignKeyConstraintException() {
        Story story = newEntity().withStakeouts(List.of(TestEcologyIdentifiers.NotFound.stakeout));

        assertThatThrownBy(() -> repository().insert(story)).isInstanceOf(ForeignKeyConstraintException.class);
        assertThat(repository().getByName(story.id())).isEmpty();
    }

    @Test
    default void update_storyLinkingAnUnknownSighting_throwsForeignKeyConstraintException() {
        Story existing = repository().getByName(TestEcologyIdentifiers.Stories.PipevineWeek.id).orElseThrow();
        Story changed = existing.withSightings(List.of(TestEcologyIdentifiers.NotFound.sighting));

        assertThatThrownBy(() -> repository().update(changed)).isInstanceOf(ForeignKeyConstraintException.class);
        assertThat(repository().getByName(existing.id())).contains(existing);
    }

    @Test
    default void update_storyLinkingAnUnknownStakeout_throwsForeignKeyConstraintException() {
        Story existing = repository().getByName(TestEcologyIdentifiers.Stories.PipevineWeek.id).orElseThrow();
        Story changed = existing.withStakeouts(List.of(TestEcologyIdentifiers.NotFound.stakeout));

        assertThatThrownBy(() -> repository().update(changed)).isInstanceOf(ForeignKeyConstraintException.class);
        assertThat(repository().getByName(existing.id())).contains(existing);
    }
}
