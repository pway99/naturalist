package com.naturalist.ecology.journal;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The whole journal as one newest-first list (the {@link JournalQuery.TimelineQuery} port). A page reads one more than its
 * size of each kind after the cursor, three selects in all, keeps the entries that are well formed, merges them in
 * the journal's order and cuts the page: the boundary falls between entries of any kind, and a kept entry beyond it
 * says there is an older page.
 */
@DomainService
class EcologyTimelineQueryImpl implements JournalQuery.TimelineQuery {

    private static final Observer observer = Observer.forClass(EcologyTimelineQueryImpl.class);

    private final JournalQuery.SightingQuery sightings;
    private final JournalQuery.StakeoutQuery stakeouts;
    private final JournalQuery.StoryQuery stories;

    EcologyTimelineQueryImpl(JournalQuery.SightingQuery sightings, JournalQuery.StakeoutQuery stakeouts,
                             JournalQuery.StoryQuery stories) {
        this.sightings = Objects.requireNonNull(sightings, "sightings");
        this.stakeouts = Objects.requireNonNull(stakeouts, "stakeouts");
        this.stories = Objects.requireNonNull(stories, "stories");
    }

    @Override
    public JournalTimeline page(NaturalistName owner, @Nullable JournalCursor cursor, Integer size) {
        MethodObserver methodObserver = observer.forMethod("page");
        methodObserver.arguments(i -> i
                .identifier(owner, "owner")
                .valueObjectOrNull(cursor, "cursor")
                .atLeast(size, 1, "size")
                .atMost(size, JournalTimeline.MAX_SIZE, "size"))
                .throwWhenInvalid();
        // one more than a page of each kind: whichever kinds the page holds, the one past it is among them
        int window = size + 1;
        List<JournalEntry> kept = new ArrayList<>();
        sightings.olderThan(owner, cursor, window).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "sighting")))
                .forEach(sighting -> kept.add(new JournalEntry.OfSighting(sighting)));
        stakeouts.olderThan(owner, cursor, window).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.aggregate(e, "stakeout")))
                .forEach(stakeout -> kept.add(new JournalEntry.OfStakeout(stakeout)));
        stories.olderThan(owner, cursor, window).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "story")))
                .forEach(story -> kept.add(new JournalEntry.OfStory(story)));
        kept.sort(JournalEntry.NEWEST_FIRST);
        List<JournalEntry> shown = List.copyOf(kept.subList(0, Math.min(size, kept.size())));
        JournalCursor older = kept.size() > size ? shown.get(shown.size() - 1).position() : null;
        return new JournalTimeline(shown, older);
    }
}
