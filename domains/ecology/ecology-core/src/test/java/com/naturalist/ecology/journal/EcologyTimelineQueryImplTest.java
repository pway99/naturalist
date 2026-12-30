package com.naturalist.ecology.journal;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.test.context.Wired;
import com.naturalist.zone.TestZoneIdentifiers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EcologyTimelineQueryImplTest {

    /** A naturalist no fixture entry belongs to, so a test's own entries are the whole journal. */
    private static final NaturalistName ROSA = NaturalistName.of("rosa-timeline");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    JournalQuery journal;

    @Test
    void page_nullOwner_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journal.timeline().page(null, null, 5))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("owner");
    }

    @Test
    void page_sizeBelowOne_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journal.timeline().page(ROSA, null, 0))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("size");
    }

    @Test
    void page_sizeOverTheCap_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journal.timeline().page(ROSA, null, JournalTimeline.MAX_SIZE + 1))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("size");
    }

    @Test
    void page_nullSize_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journal.timeline().page(ROSA, null, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("size");
    }

    @Test
    void page_atTheCap_readsWithinEachKindsLimit() {
        assertThat(journal.timeline().page(ROSA, null, JournalTimeline.MAX_SIZE).entries()).isEmpty();
    }

    @Test
    void page_interleavesTheThreeKindsNewestFirst() {
        SightingId sighting = sighting(ROSA, "2026-05-01T18:00:00Z");
        StoryId story = story(ROSA, "2026-05-02T18:00:00Z");
        StakeoutId stakeout = stakeout(ROSA, "2026-05-03T18:00:00Z");
        SightingId latest = sighting(ROSA, "2026-05-04T18:00:00Z");

        JournalTimeline timeline = journal.timeline().page(ROSA, null, 10);

        assertThat(timeline.entries()).extracting(JournalEntry::id).containsExactly(latest, stakeout, story, sighting);
        assertThat(timeline.older()).isNull();
    }

    @Test
    void page_listsAZoneStakeout() {
        StakeoutInfo watched = StakeoutInfo.ofZone(ROSA, Instant.parse("2026-05-01T18:00:00Z"), Duration.ofMinutes(10),
                TestZoneIdentifiers.Zone.Backyard.id, null, null);
        nte.getNamed(EcologyStakeoutInfoTestEntitySource.class).insert(watched);

        JournalTimeline timeline = journal.timeline().page(ROSA, null, 10);

        assertThat(timeline.entries()).extracting(JournalEntry::id).containsExactly(watched.id());
    }

    @Test
    void page_entriesOfOneInstant_areOrderedById() {
        List<String> tied = new ArrayList<>(List.of(
                NamedValues.value(sighting(ROSA, "2026-05-01T18:00:00Z")).toString(),
                NamedValues.value(sighting(ROSA, "2026-05-01T18:00:00Z")).toString(),
                NamedValues.value(stakeout(ROSA, "2026-05-01T18:00:00Z")).toString()));
        tied.sort(Comparator.naturalOrder());

        JournalTimeline timeline = journal.timeline().page(ROSA, null, 10);

        assertThat(timeline.entries()).extracting(entry -> NamedValues.value(entry.id()).toString())
                .containsExactlyElementsOf(tied);
    }

    @Test
    void page_cutsAtTheSize_andTheOlderCursorLeadsToTheRest() {
        SightingId oldest = sighting(ROSA, "2026-05-01T18:00:00Z");
        StakeoutId middle = stakeout(ROSA, "2026-05-02T18:00:00Z");
        StoryId newest = story(ROSA, "2026-05-03T18:00:00Z");

        JournalTimeline first = journal.timeline().page(ROSA, null, 2);

        assertThat(first.entries()).extracting(JournalEntry::id).containsExactly(newest, middle);
        assertThat(first.older()).isEqualTo(new JournalCursor(Instant.parse("2026-05-02T18:00:00Z"), NamedValues.value(middle)));
        JournalTimeline second = journal.timeline().page(ROSA, first.older(), 2);
        assertThat(second.entries()).extracting(JournalEntry::id).containsExactly(oldest);
        assertThat(second.older()).isNull();
    }

    @Test
    void page_exactlyAPage_hasNoOlderPage() {
        sighting(ROSA, "2026-05-01T18:00:00Z");
        stakeout(ROSA, "2026-05-02T18:00:00Z");

        JournalTimeline timeline = journal.timeline().page(ROSA, null, 2);

        assertThat(timeline.entries()).hasSize(2);
        assertThat(timeline.older()).isNull();
    }

    @Test
    void page_isTheOwnersOnly() {
        sighting(NaturalistName.of("someone-else"), "2026-05-01T18:00:00Z");

        assertThat(journal.timeline().page(ROSA, null, 10).entries()).isEmpty();
    }

    @Test
    void page_anInvalidEntry_isLeftOut_andDoesNotMakeAnOlderPage() {
        SightingId valid = sighting(ROSA, "2026-05-02T18:00:00Z");
        Sighting invalid = new Sighting(SightingId.create(), ROSA, List.of(), List.of(),
                Instant.parse("2026-05-01T18:00:00Z"), null, null, null, null, null);
        JournalQuery.SightingQuery withInvalid = withExtra(JournalQuery.SightingQuery.class, journal.sightings(), invalid);
        EcologyTimelineQueryImpl timeline = new EcologyTimelineQueryImpl(withInvalid, journal.stakeouts(), journal.stories());

        JournalTimeline page = timeline.page(ROSA, null, 1);

        assertThat(page.entries()).extracting(JournalEntry::id).containsExactly(valid);
        assertThat(page.older()).isNull();
    }

    private SightingId sighting(NaturalistName owner, String at) {
        Sighting sighting = new Sighting(SightingId.create(), owner,
                List.of(new Participant(EcologyFixtureRefs.HONEY_BEE, null, null)), List.of(), Instant.parse(at),
                null, null, null, null, null);
        nte.getNamed(EcologySightingTestEntitySource.class).insert(sighting);
        return sighting.id();
    }

    private StakeoutId stakeout(NaturalistName owner, String at) {
        StakeoutInfo stakeout = StakeoutInfo.of(owner, new Participant(EcologyFixtureRefs.BORAGE, null, null),
                Instant.parse(at), Duration.ofMinutes(10), null, null, null, null);
        nte.getNamed(EcologyStakeoutInfoTestEntitySource.class).insert(stakeout);
        return stakeout.id();
    }

    private StoryId story(NaturalistName owner, String at) {
        Story story = new Story(StoryId.create(), owner, "An afternoon", "Bees on the borage.", List.of(), List.of(),
                Instant.parse(at));
        nte.getNamed(EcologyStoryTestEntitySource.class).insert(story);
        return story.id();
    }

    /** The query, with one more entry appended to what {@code olderThan} answers. */
    private static <T> T withExtra(Class<T> type, T target, Object extra) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, called, args) -> {
            Object answer;
            try {
                answer = called.invoke(target, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
            if (called.getName().equals("olderThan")) {
                List<Object> more = new ArrayList<>((List<?>) answer);
                more.add(extra);
                return more;
            }
            return answer;
        }));
    }
}
