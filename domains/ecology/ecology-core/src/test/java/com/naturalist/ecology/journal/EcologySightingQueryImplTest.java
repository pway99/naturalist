package com.naturalist.ecology.journal;

import com.naturalist.data.EntityQuery;
import com.naturalist.data.EntityQueryContractTest;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.journal.JournalEntityCollections.SightingCollection;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.plants.PlantsDomain;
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
    JournalQuery journalQuery;

    @Override
    public EntityQuery<SightingId, Sighting, SightingCollection> query() {
        return journalQuery.sightings();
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
        assertThatThrownBy(() -> journalQuery.sightings().olderThan(null, null, 5))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("observedBy");
    }

    @Test
    void olderThan_limitBelowOne_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.sightings().olderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 0))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("limit");
    }

    @Test
    void olderThan_limitOverTheCap_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.sightings().olderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 101))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("limit");
    }

    @Test
    void olderThan_nullLimit_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.sightings().olderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("limit");
    }

    @Test
    void olderThan_returnsOnlyTheNaturalistsOwn_newestFirst_andHonoursTheCursor() {
        List<Sighting> all = journalQuery.sightings().olderThan(TestEcologyIdentifiers.Naturalists.Patrick.name, null, 10);

        assertThat(all).isNotEmpty().allMatch(each -> each.observedBy().equals(
                TestEcologyIdentifiers.Naturalists.Patrick.name));
        JournalCursor afterFirst = new JournalCursor(all.get(0).observedOn(), NamedValues.value(all.get(0).id()));
        assertThat(journalQuery.sightings().olderThan(TestEcologyIdentifiers.Naturalists.Patrick.name, afterFirst, 10))
                .containsExactlyElementsOf(all.subList(1, all.size()));
    }

    @Test
    void forNaturalist_nullNaturalist_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.sightings().forNaturalist(null, PageRequest.first(1)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("observedBy");
    }

    @Test
    void forNaturalist_nullRequest_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.sightings().forNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("request");
    }

    @Test
    void forNaturalist_returnsTheNewestSightingFirst() {
        Page<Sighting> page = journalQuery.sightings().forNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(0, 2));

        assertThat(page.content()).extracting(Sighting::id).containsExactly(
                TestEcologyIdentifiers.Sightings.EggLaying.id,
                TestEcologyIdentifiers.Sightings.BeeOnBorage.id);
        assertThat(page.hasNext()).isTrue();
    }

    @Test
    void forNaturalistAndParticipants_nullSubjects_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.sightings().forNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("subjects");
    }

    @Test
    void forNaturalistAndParticipants_returnsOnlyTheOwnersEntries() {
        SightingCollection result = journalQuery.sightings().forNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name, Set.of(EcologyFixtureRefs.BORAGE));

        assertThat(result.stream().toList()).extracting(Sighting::id).containsExactlyInAnyOrder(
                TestEcologyIdentifiers.Sightings.BeeOnBorage.id,
                TestEcologyIdentifiers.Sightings.BoxNectar.id,
                TestEcologyIdentifiers.Sightings.BoxVisitAndPollen.id);
    }

    @Test
    void forNaturalistAndParticipant_nullParticipant_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.sightings().forNaturalistAndParticipant(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, PageRequest.first(5)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("participant");
    }

    @Test
    void forNaturalistAndParticipant_returnsTheOwnersSightingsOfThatRef() {
        Page<Sighting> page = journalQuery.sightings().forNaturalistAndParticipant(
                TestEcologyIdentifiers.Naturalists.Patrick.name, EcologyFixtureRefs.BORAGE, PageRequest.first(5));

        assertThat(page.content()).extracting(Sighting::id).containsExactly(
                TestEcologyIdentifiers.Sightings.BeeOnBorage.id,
                TestEcologyIdentifiers.Sightings.BoxVisitAndPollen.id,
                TestEcologyIdentifiers.Sightings.BoxNectar.id);
    }

    @Test
    void participantsOf_nullDomain_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.sightings().participantsOf(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("domain");
    }

    @Test
    void participantsOf_returnsTheDomainsDistinctRefsOfTheOwnersJournal() {
        assertThat(journalQuery.sightings().participantsOf(
                TestEcologyIdentifiers.Naturalists.Patrick.name, new PlantsDomain()))
                .containsExactlyInAnyOrder(EcologyFixtureRefs.CALIFORNIA_PIPEVINE, EcologyFixtureRefs.BORAGE);
    }

    @Test
    void forNaturalistAndId_ownEntry_isFound() {
        assertThat(journalQuery.sightings().forNaturalistAndId(TestEcologyIdentifiers.Naturalists.Patrick.name, TestEcologyIdentifiers.Sightings.BeeOnBorage.id))
                .isPresent();
    }

    @Test
    void forNaturalistAndId_anotherNaturalistsEntryAndAMissingOne_areTheSameEmptyAnswer() {
        assertThat(journalQuery.sightings().forNaturalistAndId(TestEcologyIdentifiers.Naturalists.Delia.name, TestEcologyIdentifiers.Sightings.BeeOnBorage.id))
                .isEmpty();
        assertThat(journalQuery.sightings().forNaturalistAndId(TestEcologyIdentifiers.Naturalists.Delia.name, TestEcologyIdentifiers.NotFound.sighting))
                .isEmpty();
    }

    @Test
    void forNaturalistAndId_nullId_throwsInvariantViolationException() {
        SightingId none = null;
        assertThatThrownBy(() -> journalQuery.sightings().forNaturalistAndId(
                TestEcologyIdentifiers.Naturalists.Patrick.name, none))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("id");
    }

    @Test
    void forNaturalistAndIds_returnsOnlyTheOwnersEntriesAmongTheIds() {
        List<Sighting> found = journalQuery.sightings().forNaturalistAndIds(TestEcologyIdentifiers.Naturalists.Patrick.name,
                Set.of(TestEcologyIdentifiers.Sightings.BeeOnBorage.id, TestEcologyIdentifiers.Sightings.SchoolVisitBee.id));

        assertThat(found).extracting(Sighting::id).containsExactly(TestEcologyIdentifiers.Sightings.BeeOnBorage.id);
    }

    @Test
    void forNaturalistAndIds_nullIds_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.sightings().forNaturalistAndIds(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("ids");
    }
}
