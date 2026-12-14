package com.naturalist.ecology.log;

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
 * The whole log as one newest-first list (the {@link LogQuery.TimelineQuery} port). A page reads one more than its
 * size of each kind after the cursor, three selects in all, keeps the entries that are well formed, merges them in
 * the log's order and cuts the page: the boundary falls between entries of any kind, and a kept entry beyond it
 * says there is an older page.
 */
@DomainService
class EcologyTimelineQueryImpl implements LogQuery.TimelineQuery {

    private static final Observer observer = Observer.forClass(EcologyTimelineQueryImpl.class);

    private final LogQuery.SightingQuery sightings;
    private final LogQuery.StakeoutQuery stakeouts;
    private final LogQuery.StoryQuery stories;

    EcologyTimelineQueryImpl(LogQuery.SightingQuery sightings, LogQuery.StakeoutQuery stakeouts,
                             LogQuery.StoryQuery stories) {
        this.sightings = Objects.requireNonNull(sightings, "sightings");
        this.stakeouts = Objects.requireNonNull(stakeouts, "stakeouts");
        this.stories = Objects.requireNonNull(stories, "stories");
    }

    @Override
    public LogTimeline page(NaturalistName owner, @Nullable LogCursor cursor, Integer size) {
        MethodObserver methodObserver = observer.forMethod("page");
        methodObserver.arguments(i -> i
                .identifier(owner, "owner")
                .valueObjectOrNull(cursor, "cursor")
                .atLeast(size, 1, "size")
                .atMost(size, LogTimeline.MAX_SIZE, "size"))
                .throwWhenInvalid();
        // one more than a page of each kind: whichever kinds the page holds, the one past it is among them
        int window = size + 1;
        List<LogEntry> kept = new ArrayList<>();
        sightings.olderThan(owner, cursor, window).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "sighting")))
                .forEach(sighting -> kept.add(new LogEntry.OfSighting(sighting)));
        stakeouts.olderThan(owner, cursor, window).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.aggregate(e, "stakeout")))
                .forEach(stakeout -> kept.add(new LogEntry.OfStakeout(stakeout)));
        stories.olderThan(owner, cursor, window).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "story")))
                .forEach(story -> kept.add(new LogEntry.OfStory(story)));
        kept.sort(LogEntry.NEWEST_FIRST);
        List<LogEntry> shown = List.copyOf(kept.subList(0, Math.min(size, kept.size())));
        LogCursor older = kept.size() > size ? shown.get(shown.size() - 1).position() : null;
        return new LogTimeline(shown, older);
    }
}
