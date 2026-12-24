package com.naturalist.ecology.journal;

import com.naturalist.infrastructure.DomainService;


/**
 * The {@link JournalQuery} namespace: hands out the nested queries and does nothing else.
 */
@DomainService
class EcologyJournalQueryImpl implements JournalQuery {

    private final SightingQuery sightingQuery;
    private final StakeoutQuery stakeoutQuery;
    private final StoryQuery storyQuery;
    private final SightingPhotoQuery sightingPhotoQuery;
    private final TimelineQuery timelineQuery;
    private final PendingIdentificationQuery pendingIdentificationQuery;

    EcologyJournalQueryImpl(SightingQuery sightingQuery, StakeoutQuery stakeoutQuery, StoryQuery storyQuery,
                            SightingPhotoQuery sightingPhotoQuery, TimelineQuery timelineQuery,
                            PendingIdentificationQuery pendingIdentificationQuery) {
        this.sightingQuery = sightingQuery;
        this.stakeoutQuery = stakeoutQuery;
        this.storyQuery = storyQuery;
        this.sightingPhotoQuery = sightingPhotoQuery;
        this.timelineQuery = timelineQuery;
        this.pendingIdentificationQuery = pendingIdentificationQuery;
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

    @Override
    public PendingIdentificationQuery identifications() {
        return pendingIdentificationQuery;
    }
}
