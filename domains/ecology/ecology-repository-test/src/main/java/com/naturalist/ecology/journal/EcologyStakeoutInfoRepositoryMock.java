package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.naturalist.NaturalistName;

import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * In-memory {@link JournalRepository.StakeoutInfoRepository} backed by {@link EcologyStakeoutInfoTestEntitySource}. A
 * participant read matches the finds in {@link EcologyStakeoutFindTestEntitySource}, as the rdbms adapter's subquery does.
 */
@MockDomainService
class EcologyStakeoutInfoRepositoryMock
        extends AbstractTestEntityRepository<StakeoutId, StakeoutInfo, EcologyStakeoutInfoTestEntitySource>
        implements JournalRepository.StakeoutInfoRepository {

    private final NaturalistDatabase database;

    EcologyStakeoutInfoRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
        this.database = naturalistDatabase;
    }

    @Override
    public List<StakeoutInfo> getByNaturalistOlderThan(NaturalistName observedBy, @Nullable JournalCursor cursor, Integer limit) {
        observer().arguments("getByNaturalistOlderThan", i -> i
                .identifier(observedBy, "observedBy")
                .valueObjectOrNull(cursor, "cursor")
                .atLeast(limit, 1, "limit")
                .atMost(limit, 100, "limit"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(entry -> observedBy.equals(entry.observedBy()))
                .filter(entry -> cursor == null || cursor.admits(entry.startedOn(), NamedValues.value(entry.id())))
                .sorted(Comparator.comparing(StakeoutInfo::startedOn, Comparator.reverseOrder())
                        .thenComparing(entry -> entry.id().toString()))
                .limit(limit)
                .toList();
    }

    @Override
    public Page<StakeoutInfo> getByNaturalist(NaturalistName observedBy, PageRequest request) {
        observer().arguments("getByNaturalist", i -> i
                .identifier(observedBy, "observedBy")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        List<StakeoutInfo> newestFirst = testEntitySource().entityStream()
                .filter(stakeout -> observedBy.equals(stakeout.observedBy()))
                .sorted(Comparator.comparing(StakeoutInfo::startedOn, Comparator.reverseOrder())
                        .thenComparing(stakeout -> stakeout.id().toString()))
                .toList();
        return EcologyPaging.page(newestFirst, request);
    }

    @Override
    public List<StakeoutInfo> getByNaturalistAndParticipants(NaturalistName observedBy, Set<EntityRef> subjects) {
        observer().arguments("getByNaturalistAndParticipants", i -> i
                .identifier(observedBy, "observedBy")
                .valueObjectCollection(subjects, "subjects"))
                .throwWhenInvalid();
        // the stakeouts any of whose finds is one of the subjects, read in one pass, as the rdbms subquery reads them
        Set<StakeoutId> found = database.getNamed(EcologyStakeoutFindTestEntitySource.class).entityStream()
                .filter(find -> find.subject() != null && subjects.contains(find.subject()))
                .map(StakeoutFind::stakeoutId)
                .collect(Collectors.toSet());
        return testEntitySource().entityStream()
                .filter(stakeout -> observedBy.equals(stakeout.observedBy()))
                .filter(stakeout -> stakeout.target() != null && stakeout.target().subject() != null
                        && subjects.contains(stakeout.target().subject()) || found.contains(stakeout.id()))
                .toList();
    }

    @Override
    public List<StakeoutInfo> getByNaturalistAndIds(NaturalistName observedBy, Set<StakeoutId> ids) {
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
    public void delete(StakeoutId id) {
        observer().arguments("delete", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        // load the find source first, so its rows still referencing this stakeout are seen, as the database's own key would
        database.getNamed(EcologyStakeoutFindTestEntitySource.class);
        EcologyStoryTestEntitySource stories = database.getNamed(EcologyStoryTestEntitySource.class);
        // the stories that link it, read in one pass, so the delete can take the link out of each as the rdbms key does
        List<Story> linking = stories.entityStream()
                .filter(story -> story.stakeouts() != null && story.stakeouts().contains(id))
                .toList();
        int removed = testEntitySource().delete(Set.of(id));
        if (removed > 0) {
            linking.forEach(story -> stories.update(story.withoutStakeout(id)));
        }
    }
}
