package com.naturalist.ecology.log;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.WatchId;
import com.naturalist.naturalist.NaturalistName;

import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * In-memory {@link LogRepository.WatchRepository} backed by {@link EcologyWatchTestEntitySource}.
 */
@MockDomainService
class EcologyWatchRepositoryMock
        extends AbstractTestEntityRepository<WatchId, Watch, EcologyWatchTestEntitySource>
        implements LogRepository.WatchRepository {

    private final NaturalistDatabase database;

    EcologyWatchRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
        this.database = naturalistDatabase;
    }

    @Override
    public List<Watch> getByNaturalistOlderThan(NaturalistName observedBy, @Nullable LogCursor cursor, Integer limit) {
        observer().arguments("getByNaturalistOlderThan", i -> i
                .identifier(observedBy, "observedBy")
                .valueObjectOrNull(cursor, "cursor")
                .atLeast(limit, 1, "limit")
                .atMost(limit, 100, "limit"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(entry -> observedBy.equals(entry.observedBy()))
                .filter(entry -> cursor == null || cursor.admits(entry.startedOn(), NamedValues.value(entry.id())))
                .sorted(Comparator.comparing(Watch::startedOn, Comparator.reverseOrder())
                        .thenComparing(entry -> entry.id().toString()))
                .limit(limit)
                .toList();
    }

    @Override
    public Page<Watch> getByNaturalist(NaturalistName observedBy, PageRequest request) {
        observer().arguments("getByNaturalist", i -> i
                .identifier(observedBy, "observedBy")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        List<Watch> newestFirst = testEntitySource().entityStream()
                .filter(watch -> observedBy.equals(watch.observedBy()))
                .sorted(Comparator.comparing(Watch::startedOn, Comparator.reverseOrder())
                        .thenComparing(watch -> watch.id().toString()))
                .toList();
        return EcologyPaging.page(newestFirst, request);
    }

    @Override
    public List<Watch> getByNaturalistAndParticipants(NaturalistName observedBy, Set<EntityRef> subjects) {
        observer().arguments("getByNaturalistAndParticipants", i -> i
                .identifier(observedBy, "observedBy")
                .valueObjectCollection(subjects, "subjects"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(watch -> observedBy.equals(watch.observedBy()))
                .filter(watch -> subjects.contains(watch.target().subject())
                        || watch.found().stream().anyMatch(found -> subjects.contains(found.subject())))
                .toList();
    }

    @Override
    public List<Watch> getByNaturalistAndIds(NaturalistName observedBy, Set<WatchId> ids) {
        observer().arguments("getByNaturalistAndIds", i -> i
                .identifier(observedBy, "observedBy")
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(entry -> observedBy.equals(entry.observedBy()))
                .filter(entry -> ids.contains(entry.id()))
                .toList();
    }

    @Override
    public void delete(WatchId id) {
        observer().arguments("delete", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        EcologyStoryTestEntitySource stories = database.getNamed(EcologyStoryTestEntitySource.class);
        // the stories that link it, read in one pass, so the delete can take the link out of each as the rdbms key does
        List<Story> linking = stories.entityStream()
                .filter(story -> story.watches().contains(id))
                .toList();
        int removed = testEntitySource().delete(Set.of(id));
        if (removed > 0) {
            linking.forEach(story -> stories.update(story.withoutWatch(id)));
        }
    }
}
