package com.naturalist.ecology.log;

import com.naturalist.infrastructure.DomainService;

import java.util.Objects;

/**
 * The {@link LogQuery} namespace: hands out the nested queries and does nothing else.
 */
@DomainService
class EcologyLogQueryImpl implements LogQuery {

    private final SightingQuery sightingQuery;
    private final StakeoutQuery stakeoutQuery;
    private final StoryQuery storyQuery;
    private final SightingPhotoQuery sightingPhotoQuery;
    private final TimelineQuery timelineQuery;

    EcologyLogQueryImpl(SightingQuery sightingQuery, StakeoutQuery stakeoutQuery, StoryQuery storyQuery,
                        SightingPhotoQuery sightingPhotoQuery, TimelineQuery timelineQuery) {
        this.sightingQuery = Objects.requireNonNull(sightingQuery, "sightingQuery");
        this.stakeoutQuery = Objects.requireNonNull(stakeoutQuery, "stakeoutQuery");
        this.storyQuery = Objects.requireNonNull(storyQuery, "storyQuery");
        this.sightingPhotoQuery = Objects.requireNonNull(sightingPhotoQuery, "sightingPhotoQuery");
        this.timelineQuery = Objects.requireNonNull(timelineQuery, "timelineQuery");
    }

    @Override
    public SightingQuery sightings() {
        return sightingQuery;
    }

    @Override
    public StakeoutQuery stakeouts() {
        return stakeoutQuery;
    }

    @Override
    public StoryQuery stories() {
        return storyQuery;
    }

    @Override
    public SightingPhotoQuery photos() {
        return sightingPhotoQuery;
    }

    @Override
    public TimelineQuery timeline() {
        return timelineQuery;
    }
}
