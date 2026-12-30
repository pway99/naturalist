package com.naturalist.ecology.journal;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.test.context.Wired;
import com.naturalist.zone.TestZoneIdentifiers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EcologyStoryCommandImplTest {

    private static final NaturalistName PATRICK = TestEcologyIdentifiers.Naturalists.Patrick.name;
    private static final NaturalistName DELIA = TestEcologyIdentifiers.Naturalists.Delia.name;

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    JournalCommand.StoryCommand command;
    @Wired
    JournalQuery query;

    @Test
    void write_storesTheStoryWithItsOwnLinks() {
        StoryId id = command.write(PATRICK, "A good morning", "The bees came early.",
                List.of(TestEcologyIdentifiers.Sightings.BeeOnBorage.id),
                List.of(TestEcologyIdentifiers.Stakeouts.BorageBees.id));

        Story stored = query.stories().getByName(id).orElseThrow();
        assertThat(stored.writtenBy()).isEqualTo(PATRICK);
        assertThat(stored.sightings()).containsExactly(TestEcologyIdentifiers.Sightings.BeeOnBorage.id);
        assertThat(stored.stakeouts()).containsExactly(TestEcologyIdentifiers.Stakeouts.BorageBees.id);
    }

    @Test
    void write_linksAZoneStakeout() {
        StakeoutInfo watched = StakeoutInfo.ofZone(PATRICK, Instant.parse("2026-06-01T10:00:00Z"),
                Duration.ofMinutes(10), TestZoneIdentifiers.Zone.Backyard.id, null, null);
        nte.getNamed(EcologyStakeoutInfoTestEntitySource.class).insert(watched);

        StoryId id = command.write(PATRICK, "Ten quiet minutes", "Nothing came.", List.of(), List.of(watched.id()));

        assertThat(query.stories().getByName(id).orElseThrow().stakeouts()).containsExactly(watched.id());
    }

    @Test
    void write_linkingAnotherNaturalistsSighting_isRefusedCountedAndStoresNothing() {
        assertThatThrownBy(() -> command.write(PATRICK, "Not mine", "Borrowed.",
                List.of(TestEcologyIdentifiers.Sightings.SchoolVisitBee.id), List.of()))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyStoryCommandImpl.write.linkedSightingsOwnedByWriter"))
                .hasSize(1);
    }

    @Test
    void write_linkingAMissingSighting_isRefusedAndCounted() {
        assertThatThrownBy(() -> command.write(PATRICK, "Ghost", "Never happened.",
                List.of(TestEcologyIdentifiers.NotFound.sighting), List.of()))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyStoryCommandImpl.write.linkedSightingsFound")).hasSize(1);
    }

    @Test
    void write_linkingAnotherNaturalistsStakeout_isRefusedAndCounted() {
        assertThatThrownBy(() -> command.write(PATRICK, "Not mine", "Borrowed.",
                List.of(), List.of(TestEcologyIdentifiers.Stakeouts.SchoolBorage.id)))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyStoryCommandImpl.write.linkedStakeoutsOwnedByWriter")).hasSize(1);
    }

    @Test
    void write_linkIdThatIsNotVersionSeven_isRefused() {
        SightingId notSeven = SightingId.of(UUID.fromString("123e4567-e89b-42d3-a456-426614174000"));

        assertThatThrownBy(() -> command.write(PATRICK, "Odd", "Id.", List.of(notSeven), List.of()))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void write_withoutItsLists_isRefusedAndCountsEachOnce() {
        assertThatThrownBy(() -> command.write(PATRICK, "No lists", "None given.", null, null))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(nte.counts().violations("EcologyStoryCommandImpl.write.linkedSightings")).hasSize(1);
        assertThat(nte.counts().violations("EcologyStoryCommandImpl.write.linkedStakeouts")).hasSize(1);
    }

    @Test
    void revise_changesTheStoredStory() {
        Story original = query.stories().getByName(TestEcologyIdentifiers.Stories.BorageAfternoon.id).orElseThrow();

        command.revise(PATRICK, original.withBody("A longer account."));

        assertThat(query.stories().getByName(original.id()).orElseThrow().body()).isEqualTo("A longer account.");
    }

    @Test
    void revise_byAnotherNaturalist_isRefusedCountedAndChangesNothing() {
        Story original = query.stories().getByName(TestEcologyIdentifiers.Stories.BorageAfternoon.id).orElseThrow();

        assertThatThrownBy(() -> command.revise(DELIA, original.withBody("Not yours.")))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyStoryCommandImpl.revise.ownedByViewer")).hasSize(1);
        assertThat(query.stories().getByName(original.id()).orElseThrow()).isEqualTo(original);
    }

    @Test
    void revise_missingId_isRefusedAndCounted() {
        Story original = query.stories().getByName(TestEcologyIdentifiers.Stories.BorageAfternoon.id).orElseThrow();
        Story missing = new Story(TestEcologyIdentifiers.NotFound.story, PATRICK, original.title(), original.body(),
                List.of(), List.of(), original.writtenOn());

        assertThatThrownBy(() -> command.revise(PATRICK, missing)).isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyStoryCommandImpl.revise.entryFound")).hasSize(1);
    }

    @Test
    void revise_linkingAnotherNaturalistsSighting_isRefusedAndChangesNothing() {
        Story original = query.stories().getByName(TestEcologyIdentifiers.Stories.BorageAfternoon.id).orElseThrow();

        assertThatThrownBy(() -> command.revise(PATRICK,
                original.withSightings(List.of(TestEcologyIdentifiers.Sightings.SchoolVisitBee.id))))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(query.stories().getByName(original.id()).orElseThrow()).isEqualTo(original);
    }

    @Test
    void delete_byAnotherNaturalist_isRefusedCountedAndDeletesNothing() {
        assertThatThrownBy(() -> command.delete(DELIA, TestEcologyIdentifiers.Stories.BorageAfternoon.id))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyStoryCommandImpl.delete.ownedByViewer")).hasSize(1);
        assertThat(query.stories().getByName(TestEcologyIdentifiers.Stories.BorageAfternoon.id)).isPresent();
    }

    @Test
    void delete_missingId_isRefusedAndCounted() {
        assertThatThrownBy(() -> command.delete(PATRICK, TestEcologyIdentifiers.NotFound.story))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyStoryCommandImpl.delete.entryFound")).hasSize(1);
    }

    @Test
    void delete_removesTheStory() {
        command.delete(PATRICK, TestEcologyIdentifiers.Stories.BorageAfternoon.id);

        assertThat(query.stories().getByName(TestEcologyIdentifiers.Stories.BorageAfternoon.id)).isEmpty();
    }

    @Test
    void reviseById_appliesTheChangeToTheStoredStory() {
        StoryId id = TestEcologyIdentifiers.Stories.BorageAfternoon.id;

        command.revise(PATRICK, id, stored -> stored.withTitle("A better title"));

        assertThat(query.stories().getByName(id).orElseThrow().title()).isEqualTo("A better title");
    }

    @Test
    void reviseById_byAnotherNaturalistOrForAMissingId_isRefusedAndCounted() {
        StoryId id = TestEcologyIdentifiers.Stories.BorageAfternoon.id;

        assertThatThrownBy(() -> command.revise(DELIA, id, stored -> stored.withTitle("Not yours")))
                .isInstanceOf(EntryNotFoundException.class);
        assertThatThrownBy(() -> command.revise(PATRICK, TestEcologyIdentifiers.NotFound.story,
                stored -> stored.withTitle("Nothing here")))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyStoryCommandImpl.revise.ownedByViewer")).hasSize(1);
        assertThat(nte.counts().violations("EcologyStoryCommandImpl.revise.entryFound")).hasSize(1);
    }

    @Test
    void reviseById_aChangeThatMovesTheId_isRefusedCountedAndWritesNothing() {
        StoryId id = TestEcologyIdentifiers.Stories.BorageAfternoon.id;
        Story original = query.stories().getByName(id).orElseThrow();

        assertThatThrownBy(() -> command.revise(PATRICK, id, stored -> new Story(StoryId.create(),
                stored.writtenBy(), "Moved", stored.body(), stored.sightings(), stored.stakeouts(),
                stored.writtenOn())))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyStoryCommandImpl.revise.idUnchanged")).hasSize(1);
        assertThat(query.stories().getByName(id).orElseThrow()).isEqualTo(original);
    }
}
