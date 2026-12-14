package com.naturalist.ecology.log;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.WatchId;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.naturalist.NaturalistName;

import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * In-memory {@link LogRepository.StoryRepository} backed by {@link EcologyStoryTestEntitySource}.
 */
@MockDomainService
class EcologyStoryRepositoryMock
        extends AbstractTestEntityRepository<StoryId, Story, EcologyStoryTestEntitySource>
        implements LogRepository.StoryRepository {

    private final NaturalistDatabase database;

    EcologyStoryRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
        this.database = naturalistDatabase;
    }

    @Override
    protected void doInsert(Story entity) {
        requireLinksExist(entity);
        super.doInsert(entity);
    }

    @Override
    protected void doUpdate(Story entity) {
        requireLinksExist(entity);
        super.doUpdate(entity);
    }

    @Override
    protected Story doSave(Story entity) {
        requireLinksExist(entity);
        return super.doSave(entity);
    }

    /**
     * A story's links are hard references, as the rdbms keys make them: a story linking a sighting or watch that
     * does not exist is refused. Each kind is resolved in one pass over its source, not one lookup per link.
     */
    private void requireLinksExist(Story story) {
        Set<SightingId> knownSightings = database.getNamed(EcologySightingTestEntitySource.class).entityStream()
                .map(Sighting::id)
                .collect(Collectors.toSet());
        SightingId unknownSighting = null;
        for (SightingId sighting : story.sightings()) {
            if (!knownSightings.contains(sighting)) {
                unknownSighting = sighting;
                break;
            }
        }
        final SightingId missingSighting = unknownSighting;
        observer().state("requireLinksExist", i -> i.isTrue(missingSighting == null, "sightingExists"))
                .throwWhenInvalid(() -> new ForeignKeyConstraintException(story, "sightings", missingSighting));
        Set<WatchId> knownWatches = database.getNamed(EcologyWatchTestEntitySource.class).entityStream()
                .map(Watch::id)
                .collect(Collectors.toSet());
        WatchId unknownWatch = null;
        for (WatchId watch : story.watches()) {
            if (!knownWatches.contains(watch)) {
                unknownWatch = watch;
                break;
            }
        }
        final WatchId missingWatch = unknownWatch;
        observer().state("requireLinksExist", i -> i.isTrue(missingWatch == null, "watchExists"))
                .throwWhenInvalid(() -> new ForeignKeyConstraintException(story, "watches", missingWatch));
    }

    @Override
    public List<Story> getByNaturalistOlderThan(NaturalistName writtenBy, @Nullable LogCursor cursor, Integer limit) {
        observer().arguments("getByNaturalistOlderThan", i -> i
                .identifier(writtenBy, "writtenBy")
                .valueObjectOrNull(cursor, "cursor")
                .atLeast(limit, 1, "limit")
                .atMost(limit, 100, "limit"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(entry -> writtenBy.equals(entry.writtenBy()))
                .filter(entry -> cursor == null || cursor.admits(entry.writtenOn(), NamedValues.value(entry.id())))
                .sorted(Comparator.comparing(Story::writtenOn, Comparator.reverseOrder())
                        .thenComparing(entry -> entry.id().toString()))
                .limit(limit)
                .toList();
    }

    @Override
    public Page<Story> getByNaturalist(NaturalistName writtenBy, PageRequest request) {
        observer().arguments("getByNaturalist", i -> i
                .identifier(writtenBy, "writtenBy")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        List<Story> newestFirst = testEntitySource().entityStream()
                .filter(story -> writtenBy.equals(story.writtenBy()))
                .sorted(Comparator.comparing(Story::writtenOn, Comparator.reverseOrder())
                        .thenComparing(story -> story.id().toString()))
                .toList();
        return EcologyPaging.page(newestFirst, request);
    }

    @Override
    public List<Story> getBySighting(SightingId sighting) {
        observer().arguments("getBySighting", i -> i
                .entityId(sighting, "sighting"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(story -> story.sightings().contains(sighting))
                .toList();
    }

    @Override
    public List<Story> getByWatch(WatchId watch) {
        observer().arguments("getByWatch", i -> i
                .entityId(watch, "watch"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(story -> story.watches().contains(watch))
                .toList();
    }

    @Override
    public void delete(StoryId id) {
        observer().arguments("delete", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        testEntitySource().delete(Set.of(id));
    }
}
