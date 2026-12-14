package com.naturalist.ecology.log;

import com.naturalist.data.EntityQuery;
import com.naturalist.data.EntityQueryContractTest;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.WatchId;
import com.naturalist.ecology.log.LogEntityCollections.WatchCollection;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EcologyWatchQueryImplTest
        implements EntityQueryContractTest<WatchId, Watch, WatchCollection> {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    LogQuery logQuery;

    @Override
    public EntityQuery<WatchId, Watch, WatchCollection> query() {
        return logQuery.watches();
    }

    @Override
    public WatchId notFoundName() {
        return TestEcologyIdentifiers.NotFound.watch;
    }

    @Override
    public List<WatchId> knownEntityNames() {
        return List.of(
                TestEcologyIdentifiers.Watches.BorageBees.id,
                TestEcologyIdentifiers.Watches.PipevineEmpty.id);
    }

    @Test
    void olderThan_nullNaturalist_throwsInvariantViolationException() {
        assertThatThrownBy(() -> logQuery.watches().olderThan(null, null, 5))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("observedBy");
    }

    @Test
    void olderThan_limitBelowOne_throwsInvariantViolationException() {
        assertThatThrownBy(() -> logQuery.watches().olderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 0))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("limit");
    }

    @Test
    void olderThan_limitOverTheCap_throwsInvariantViolationException() {
        assertThatThrownBy(() -> logQuery.watches().olderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 101))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("limit");
    }

    @Test
    void olderThan_nullLimit_throwsInvariantViolationException() {
        assertThatThrownBy(() -> logQuery.watches().olderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("limit");
    }

    @Test
    void olderThan_returnsOnlyTheNaturalistsOwn_newestFirst_andHonoursTheCursor() {
        List<Watch> all = logQuery.watches().olderThan(TestEcologyIdentifiers.Naturalists.Patrick.name, null, 10);

        assertThat(all).isNotEmpty().allMatch(each -> each.observedBy().equals(
                TestEcologyIdentifiers.Naturalists.Patrick.name));
        LogCursor afterFirst = new LogCursor(all.get(0).startedOn(), NamedValues.value(all.get(0).id()));
        assertThat(logQuery.watches().olderThan(TestEcologyIdentifiers.Naturalists.Patrick.name, afterFirst, 10))
                .containsExactlyElementsOf(all.subList(1, all.size()));
    }

    @Test
    void forNaturalist_nullNaturalist_throwsInvariantViolationException() {
        assertThatThrownBy(() -> logQuery.watches().forNaturalist(null, PageRequest.first(1)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("observedBy");
    }

    @Test
    void forNaturalist_nullRequest_throwsInvariantViolationException() {
        assertThatThrownBy(() -> logQuery.watches().forNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("request");
    }

    @Test
    void forNaturalist_returnsTheNewestWatchFirst() {
        Page<Watch> page = logQuery.watches().forNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(0, 2));

        assertThat(page.content()).extracting(Watch::id).containsExactly(
                TestEcologyIdentifiers.Watches.PipevineEggs.id,
                TestEcologyIdentifiers.Watches.PipevineEmpty.id);
        assertThat(page.hasNext()).isTrue();
    }

    @Test
    void forNaturalistAndParticipants_nullSubjects_throwsInvariantViolationException() {
        assertThatThrownBy(() -> logQuery.watches().forNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("subjects");
    }

    @Test
    void forNaturalistAndParticipants_returnsOnlyTheOwnersEntries() {
        WatchCollection result = logQuery.watches().forNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name, Set.of(EcologyFixtureRefs.HONEY_BEE));

        assertThat(result.stream().toList()).extracting(Watch::id)
                .containsExactly(TestEcologyIdentifiers.Watches.BorageBees.id);
    }

    @Test
    void forNaturalistAndId_ownEntry_isFound() {
        assertThat(logQuery.watches().forNaturalistAndId(TestEcologyIdentifiers.Naturalists.Patrick.name, TestEcologyIdentifiers.Watches.BorageBees.id))
                .isPresent();
    }

    @Test
    void forNaturalistAndId_anotherNaturalistsEntryAndAMissingOne_areTheSameEmptyAnswer() {
        assertThat(logQuery.watches().forNaturalistAndId(TestEcologyIdentifiers.Naturalists.Delia.name, TestEcologyIdentifiers.Watches.BorageBees.id))
                .isEmpty();
        assertThat(logQuery.watches().forNaturalistAndId(TestEcologyIdentifiers.Naturalists.Delia.name, TestEcologyIdentifiers.NotFound.watch))
                .isEmpty();
    }

    @Test
    void forNaturalistAndId_nullId_throwsInvariantViolationException() {
        WatchId none = null;
        assertThatThrownBy(() -> logQuery.watches().forNaturalistAndId(
                TestEcologyIdentifiers.Naturalists.Patrick.name, none))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("id");
    }

    @Test
    void forNaturalistAndIds_returnsOnlyTheOwnersEntriesAmongTheIds() {
        List<Watch> found = logQuery.watches().forNaturalistAndIds(TestEcologyIdentifiers.Naturalists.Patrick.name,
                Set.of(TestEcologyIdentifiers.Watches.BorageBees.id, TestEcologyIdentifiers.Watches.SchoolBorage.id));

        assertThat(found).extracting(Watch::id).containsExactly(TestEcologyIdentifiers.Watches.BorageBees.id);
    }

    @Test
    void forNaturalistAndIds_nullIds_throwsInvariantViolationException() {
        assertThatThrownBy(() -> logQuery.watches().forNaturalistAndIds(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("ids");
    }
}
