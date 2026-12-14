package com.naturalist.ecology.log;

import com.naturalist.data.EntityQuery;
import com.naturalist.data.EntityQueryContractTest;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.log.LogEntityCollections.SightingCollection;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EcologySightingQueryImplTest
        implements EntityQueryContractTest<SightingId, Sighting, SightingCollection> {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    LogQuery logQuery;

    @Override
    public EntityQuery<SightingId, Sighting, SightingCollection> query() {
        return logQuery.sightings();
    }

    @Override
    public SightingId notFoundName() {
        return TestEcologyIdentifiers.NotFound.sighting;
    }

    @Override
    public List<SightingId> knownEntityNames() {
        return List.of(
                TestEcologyIdentifiers.Sightings.PipevineLarvae.id,
                TestEcologyIdentifiers.Sightings.BeeOnBorage.id);
    }

    @Test
    void olderThan_nullNaturalist_throwsInvariantViolationException() {
        assertThatThrownBy(() -> logQuery.sightings().olderThan(null, null, 5))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("observedBy");
    }

    @Test
    void olderThan_limitBelowOne_throwsInvariantViolationException() {
        assertThatThrownBy(() -> logQuery.sightings().olderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 0))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("limit");
    }

    @Test
    void olderThan_limitOverTheCap_throwsInvariantViolationException() {
        assertThatThrownBy(() -> logQuery.sightings().olderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 101))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("limit");
    }

    @Test
    void olderThan_nullLimit_throwsInvariantViolationException() {
        assertThatThrownBy(() -> logQuery.sightings().olderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("limit");
    }

    @Test
    void olderThan_returnsOnlyTheNaturalistsOwn_newestFirst_andHonoursTheCursor() {
        List<Sighting> all = logQuery.sightings().olderThan(TestEcologyIdentifiers.Naturalists.Patrick.name, null, 10);

        assertThat(all).isNotEmpty().allMatch(each -> each.observedBy().equals(
                TestEcologyIdentifiers.Naturalists.Patrick.name));
        LogCursor afterFirst = new LogCursor(all.get(0).observedOn(), NamedValues.value(all.get(0).id()));
        assertThat(logQuery.sightings().olderThan(TestEcologyIdentifiers.Naturalists.Patrick.name, afterFirst, 10))
                .containsExactlyElementsOf(all.subList(1, all.size()));
    }

    @Test
    void forNaturalist_nullNaturalist_throwsInvariantViolationException() {
        assertThatThrownBy(() -> logQuery.sightings().forNaturalist(null, PageRequest.first(1)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("observedBy");
    }

    @Test
    void forNaturalist_nullRequest_throwsInvariantViolationException() {
        assertThatThrownBy(() -> logQuery.sightings().forNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("request");
    }

    @Test
    void forNaturalist_returnsTheNewestSightingFirst() {
        Page<Sighting> page = logQuery.sightings().forNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(0, 2));

        assertThat(page.content()).extracting(Sighting::id).containsExactly(
                TestEcologyIdentifiers.Sightings.EggLaying.id,
                TestEcologyIdentifiers.Sightings.BeeOnBorage.id);
        assertThat(page.hasNext()).isTrue();
    }

    @Test
    void forNaturalistAndParticipants_nullSubjects_throwsInvariantViolationException() {
        assertThatThrownBy(() -> logQuery.sightings().forNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("subjects");
    }

    @Test
    void forNaturalistAndParticipants_returnsOnlyTheOwnersEntries() {
        SightingCollection result = logQuery.sightings().forNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name, Set.of(EcologyFixtureRefs.BORAGE));

        assertThat(result.stream().toList()).extracting(Sighting::id)
                .containsExactly(TestEcologyIdentifiers.Sightings.BeeOnBorage.id);
    }

    @Test
    void forNaturalistAndId_ownEntry_isFound() {
        assertThat(logQuery.sightings().forNaturalistAndId(TestEcologyIdentifiers.Naturalists.Patrick.name, TestEcologyIdentifiers.Sightings.BeeOnBorage.id))
                .isPresent();
    }

    @Test
    void forNaturalistAndId_anotherNaturalistsEntryAndAMissingOne_areTheSameEmptyAnswer() {
        assertThat(logQuery.sightings().forNaturalistAndId(TestEcologyIdentifiers.Naturalists.Delia.name, TestEcologyIdentifiers.Sightings.BeeOnBorage.id))
                .isEmpty();
        assertThat(logQuery.sightings().forNaturalistAndId(TestEcologyIdentifiers.Naturalists.Delia.name, TestEcologyIdentifiers.NotFound.sighting))
                .isEmpty();
    }

    @Test
    void forNaturalistAndId_nullId_throwsInvariantViolationException() {
        SightingId none = null;
        assertThatThrownBy(() -> logQuery.sightings().forNaturalistAndId(
                TestEcologyIdentifiers.Naturalists.Patrick.name, none))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("id");
    }

    @Test
    void forNaturalistAndIds_returnsOnlyTheOwnersEntriesAmongTheIds() {
        List<Sighting> found = logQuery.sightings().forNaturalistAndIds(TestEcologyIdentifiers.Naturalists.Patrick.name,
                Set.of(TestEcologyIdentifiers.Sightings.BeeOnBorage.id, TestEcologyIdentifiers.Sightings.SchoolVisitBee.id));

        assertThat(found).extracting(Sighting::id).containsExactly(TestEcologyIdentifiers.Sightings.BeeOnBorage.id);
    }

    @Test
    void forNaturalistAndIds_nullIds_throwsInvariantViolationException() {
        assertThatThrownBy(() -> logQuery.sightings().forNaturalistAndIds(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("ids");
    }
}
