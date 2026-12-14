package com.naturalist.ecology.journal;

import com.naturalist.data.EntityQuery;
import com.naturalist.data.EntityQueryContractTest;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.journal.JournalEntityCollections.StoryCollection;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EcologyStoryQueryImplTest
        implements EntityQueryContractTest<StoryId, Story, StoryCollection> {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    JournalQuery journalQuery;

    @Override
    public EntityQuery<StoryId, Story, StoryCollection> query() {
        return journalQuery.stories();
    }

    @Override
    public StoryId notFoundName() {
        return TestEcologyIdentifiers.NotFound.story;
    }

    @Override
    public List<StoryId> knownEntityNames() {
        return List.of(
                TestEcologyIdentifiers.Stories.BorageAfternoon.id,
                TestEcologyIdentifiers.Stories.PipevineWeek.id);
    }

    @Test
    void olderThan_nullNaturalist_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.stories().olderThan(null, null, 5))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("writtenBy");
    }

    @Test
    void olderThan_limitBelowOne_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.stories().olderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 0))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("limit");
    }

    @Test
    void olderThan_limitOverTheCap_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.stories().olderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, 101))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("limit");
    }

    @Test
    void olderThan_nullLimit_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.stories().olderThan(
                TestEcologyIdentifiers.Naturalists.Patrick.name, null, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("limit");
    }

    @Test
    void olderThan_returnsOnlyTheNaturalistsOwn_newestFirst_andHonoursTheCursor() {
        List<Story> all = journalQuery.stories().olderThan(TestEcologyIdentifiers.Naturalists.Patrick.name, null, 10);

        assertThat(all).isNotEmpty().allMatch(each -> each.writtenBy().equals(
                TestEcologyIdentifiers.Naturalists.Patrick.name));
        JournalCursor afterFirst = new JournalCursor(all.get(0).writtenOn(), NamedValues.value(all.get(0).id()));
        assertThat(journalQuery.stories().olderThan(TestEcologyIdentifiers.Naturalists.Patrick.name, afterFirst, 10))
                .containsExactlyElementsOf(all.subList(1, all.size()));
    }

    @Test
    void forNaturalist_nullNaturalist_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.stories().forNaturalist(null, PageRequest.first(1)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("writtenBy");
    }

    @Test
    void forNaturalist_returnsTheNewestStoryFirst() {
        Page<Story> page = journalQuery.stories().forNaturalist(
                TestEcologyIdentifiers.Naturalists.Patrick.name, PageRequest.of(0, 1));

        assertThat(page.content()).extracting(Story::id)
                .containsExactly(TestEcologyIdentifiers.Stories.BorageAfternoon.id);
        assertThat(page.hasNext()).isTrue();
    }

    @Test
    void forSighting_nullSighting_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.stories().forSighting(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("sighting");
    }

    @Test
    void forSighting_returnsTheStoriesThatLinkIt() {
        StoryCollection result = journalQuery.stories().forSighting(TestEcologyIdentifiers.Sightings.EggLaying.id);

        assertThat(result.stream().toList()).extracting(Story::id)
                .containsExactly(TestEcologyIdentifiers.Stories.PipevineWeek.id);
    }

    @Test
    void forStakeout_nullStakeout_throwsInvariantViolationException() {
        assertThatThrownBy(() -> journalQuery.stories().forStakeout(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("stakeout");
    }

    @Test
    void forStakeout_returnsTheStoriesThatLinkIt() {
        StoryCollection result = journalQuery.stories().forStakeout(TestEcologyIdentifiers.Stakeouts.SchoolBorage.id);

        assertThat(result.stream().toList()).extracting(Story::id)
                .containsExactly(TestEcologyIdentifiers.Stories.SchoolVisit.id);
    }

    @Test
    void forNaturalistAndId_ownEntry_isFound() {
        assertThat(journalQuery.stories().forNaturalistAndId(TestEcologyIdentifiers.Naturalists.Patrick.name, TestEcologyIdentifiers.Stories.BorageAfternoon.id))
                .isPresent();
    }

    @Test
    void forNaturalistAndId_anotherNaturalistsEntryAndAMissingOne_areTheSameEmptyAnswer() {
        assertThat(journalQuery.stories().forNaturalistAndId(TestEcologyIdentifiers.Naturalists.Delia.name, TestEcologyIdentifiers.Stories.BorageAfternoon.id))
                .isEmpty();
        assertThat(journalQuery.stories().forNaturalistAndId(TestEcologyIdentifiers.Naturalists.Delia.name, TestEcologyIdentifiers.NotFound.story))
                .isEmpty();
    }

    @Test
    void forNaturalistAndId_nullId_throwsInvariantViolationException() {
        StoryId none = null;
        assertThatThrownBy(() -> journalQuery.stories().forNaturalistAndId(
                TestEcologyIdentifiers.Naturalists.Patrick.name, none))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("id");
    }
}
