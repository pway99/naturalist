package com.naturalist.ecology.journal;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.ecology.journal.JournalEntityCollections.StakeoutCollection;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The stakeout query answers whole aggregates; a {@link Stakeout} is not a named entity, so the read-by-id contract of
 * {@code EntityQueryContractTest} does not apply. Each read is the infos' read plus one batched read of their finds,
 * which the N+1 gate the extension arms holds it to.
 */
class EcologyStakeoutQueryImplTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    JournalQuery journalQuery;

    @Test
    void forNaturalistAndId_assemblesTheStakeoutWithItsFinds() {
        Stakeout stakeout = journalQuery.stakeouts().forNaturalistAndId(TestEcologyIdentifiers.Naturalists.Patrick.name,
                TestEcologyIdentifiers.Stakeouts.BorageBees.id).orElseThrow();

        assertThat(stakeout.finds()).extracting(StakeoutFind::id)
                .containsExactly(TestEcologyIdentifiers.Stakeouts.BorageBees.Finds.HoneyBees.id);
        assertThat(stakeout.finds()).allMatch(find -> find.stakeoutId().equals(stakeout.id()));
    }

    /** Several stakeouts, each with its own finds and an empty one with none, from one read of each kind. */
    @Test
    void forNaturalist_givesEachStakeoutItsOwnFinds() {
        Page<Stakeout> page = journalQuery.stakeouts().forNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(0, 10));

        assertThat(page.content()).hasSize(3).allMatch(each ->
                each.finds().stream().allMatch(find -> find.stakeoutId().equals(each.id())));
        assertThat(page.content()).filteredOn(each -> each.id().equals(TestEcologyIdentifiers.Stakeouts.PipevineEmpty.id))
                .singleElement().satisfies(empty -> assertThat(empty.finds()).isEmpty());
        assertThat(page.content()).filteredOn(each -> each.id().equals(TestEcologyIdentifiers.Stakeouts.PipevineEggs.id))
                .singleElement().satisfies(eggs -> assertThat(eggs.finds()).extracting(StakeoutFind::id)
                .containsExactly(TestEcologyIdentifiers.Stakeouts.PipevineEggs.Finds.Swallowtail.id));
    }

    @Test
    void olderThan_nullNaturalist_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.stakeouts().olderThan(null, null, 5))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("observedBy");
    }

    @Test
    void olderThan_limitBelowOne_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.stakeouts().olderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 0))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("limit");
    }

    @Test
    void olderThan_limitOverTheCap_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.stakeouts().olderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 101))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("limit");
    }

    @Test
    void olderThan_nullLimit_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.stakeouts().olderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("limit");
    }

    @Test
    void olderThan_returnsOnlyTheNaturalistsOwn_newestFirst_andHonoursTheCursor() {
        List<Stakeout> all = journalQuery.stakeouts().olderThan(TestEcologyIdentifiers.Naturalists.Patrick.name, null, 10);

        assertThat(all).isNotEmpty().allMatch(each -> each.observedBy().equals(
                TestEcologyIdentifiers.Naturalists.Patrick.name));
        JournalCursor afterFirst = new JournalCursor(all.get(0).startedOn(), NamedValues.value(all.get(0).id()));
        assertThat(journalQuery.stakeouts().olderThan(TestEcologyIdentifiers.Naturalists.Patrick.name, afterFirst, 10))
                .containsExactlyElementsOf(all.subList(1, all.size()));
    }

    @Test
    void forNaturalist_nullNaturalist_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.stakeouts().forNaturalist(null, PageRequest.first(1)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("observedBy");
    }

    @Test
    void forNaturalist_nullRequest_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.stakeouts().forNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("request");
    }

    @Test
    void forNaturalist_returnsTheNewestStakeoutFirst() {
        Page<Stakeout> page = journalQuery.stakeouts().forNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(0, 2));

        assertThat(page.content()).extracting(Stakeout::id).containsExactly(
                TestEcologyIdentifiers.Stakeouts.PipevineEggs.id,
                TestEcologyIdentifiers.Stakeouts.PipevineEmpty.id);
        assertThat(page.hasNext()).isTrue();
    }

    @Test
    void forNaturalistAndParticipants_nullSubjects_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.stakeouts().forNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("subjects");
    }

    @Test
    void forNaturalistAndParticipants_returnsOnlyTheOwnersEntries() {
        StakeoutCollection result = journalQuery.stakeouts().forNaturalistAndParticipants(
                TestEcologyIdentifiers.Naturalists.Patrick.name, Set.of(EcologyFixtureRefs.HONEY_BEE));

        assertThat(result.stream().toList()).extracting(Stakeout::id)
                .containsExactly(TestEcologyIdentifiers.Stakeouts.BorageBees.id);
    }

    @Test
    void forNaturalistAndId_ownEntry_isFound() {
        assertThat(journalQuery.stakeouts().forNaturalistAndId(TestEcologyIdentifiers.Naturalists.Patrick.name, TestEcologyIdentifiers.Stakeouts.BorageBees.id))
                .isPresent();
    }

    @Test
    void forNaturalistAndId_anotherNaturalistsEntryAndAMissingOne_areTheSameEmptyAnswer() {
        assertThat(journalQuery.stakeouts().forNaturalistAndId(TestEcologyIdentifiers.Naturalists.Delia.name, TestEcologyIdentifiers.Stakeouts.BorageBees.id))
                .isEmpty();
        assertThat(journalQuery.stakeouts().forNaturalistAndId(TestEcologyIdentifiers.Naturalists.Delia.name, TestEcologyIdentifiers.NotFound.stakeout))
                .isEmpty();
    }

    @Test
    void forNaturalistAndId_nullId_throwsInvariantViolationException() {
        StakeoutId none = null;
        assertThatThrownBy(() -> journalQuery.stakeouts().forNaturalistAndId(
                TestEcologyIdentifiers.Naturalists.Patrick.name, none))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("id");
    }

    @Test
    void forNaturalistAndIds_returnsOnlyTheOwnersEntriesAmongTheIds() {
        List<Stakeout> found = journalQuery.stakeouts().forNaturalistAndIds(TestEcologyIdentifiers.Naturalists.Patrick.name,
                Set.of(TestEcologyIdentifiers.Stakeouts.BorageBees.id, TestEcologyIdentifiers.Stakeouts.SchoolBorage.id));

        assertThat(found).extracting(Stakeout::id).containsExactly(TestEcologyIdentifiers.Stakeouts.BorageBees.id);
    }

    @Test
    void forNaturalistAndIds_nullIds_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.stakeouts().forNaturalistAndIds(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("ids");
    }
}
