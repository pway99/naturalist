package com.naturalist.ecology.log;

import com.naturalist.catalog.Catalog;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.WatchId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.test.context.Fake;
import com.naturalist.test.context.Wired;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.subzone.SubZoneName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EcologyWatchCommandImplTest {

    private static final NaturalistName PATRICK = TestEcologyIdentifiers.Naturalists.Patrick.name;
    private static final NaturalistName DELIA = TestEcologyIdentifiers.Naturalists.Delia.name;
    private static final Instant WHEN = Instant.parse("2026-06-01T10:00:00Z");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Fake
    Catalog catalog = EcologyTestCatalog.create();
    @Wired
    LogCommand.WatchCommand command;
    @Wired
    LogQuery query;

    private Participant borage() {
        return new Participant(EcologyFixtureRefs.BORAGE, null, null);
    }

    @Test
    void record_storesTheWatchForTheNaturalist_andAnEmptyFoundIsData() {
        WatchId id = command.record(PATRICK, borage(), WHEN, Duration.ofMinutes(10), List.of(),
                ZoneName.of("backyard"), SubZoneName.of("backyard-north"), null);

        Watch stored = query.watches().getByName(id).orElseThrow();
        assertThat(stored.observedBy()).isEqualTo(PATRICK);
        assertThat(stored.found()).isEmpty();
        assertThat(stored.duration()).isEqualTo(Duration.ofMinutes(10));
    }

    @Test
    void record_uncataloguedFind_isRefusedCountedAndStoresNothing() {
        assertThatThrownBy(() -> command.record(PATRICK, borage(), WHEN, Duration.ofMinutes(10),
                List.of(new Watch.Found(EcologyFixtureRefs.WHITE_CLOVER, InteractionKind.VISITS, 1)),
                null, null, null))
                .isInstanceOf(UnknownParticipantException.class);

        assertThat(nte.counts().violations("EcologyWatchCommandImpl.record.participantsCatalogued")).hasSize(1);
    }

    @Test
    void record_unknownZone_isRefusedAndCounted() {
        assertThatThrownBy(() -> command.record(PATRICK, borage(), WHEN, Duration.ofMinutes(10), List.of(),
                ZoneName.of("unobtainium-zone"), null, null))
                .isInstanceOf(UnknownZoneException.class);

        assertThat(nte.counts().violations("EcologyWatchCommandImpl.record.zoneExists")).hasSize(1);
    }

    @Test
    void record_subZoneOutsideItsZone_isRefusedAndCounted() {
        assertThatThrownBy(() -> command.record(PATRICK, borage(), WHEN, Duration.ofMinutes(10), List.of(),
                ZoneName.of("box-1"), SubZoneName.of("backyard-north"), null))
                .isInstanceOf(UnknownZoneException.class);

        assertThat(nte.counts().violations("EcologyWatchCommandImpl.record.subZoneInZone")).hasSize(1);
    }

    @Test
    void correct_changesTheStoredWatch() {
        Watch original = query.watches().getByName(TestEcologyIdentifiers.Watches.BorageBees.id).orElseThrow();

        command.correct(PATRICK, original.withNotes("Counted again."));

        assertThat(query.watches().getByName(original.id()).orElseThrow().notes()).isEqualTo("Counted again.");
    }

    @Test
    void correct_byAnotherNaturalist_isRefusedCountedAndChangesNothing() {
        Watch original = query.watches().getByName(TestEcologyIdentifiers.Watches.BorageBees.id).orElseThrow();

        assertThatThrownBy(() -> command.correct(DELIA, original.withNotes("Not yours.")))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyWatchCommandImpl.correct.ownedByViewer")).hasSize(1);
        assertThat(query.watches().getByName(original.id()).orElseThrow()).isEqualTo(original);
    }

    @Test
    void correct_missingId_isRefusedAndCounted() {
        Watch original = query.watches().getByName(TestEcologyIdentifiers.Watches.BorageBees.id).orElseThrow();
        Watch missing = new Watch(TestEcologyIdentifiers.NotFound.watch, PATRICK, original.target(),
                original.startedOn(), original.duration(), original.found(), null, null, null, null);

        assertThatThrownBy(() -> command.correct(PATRICK, missing)).isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyWatchCommandImpl.correct.entryFound")).hasSize(1);
    }

    @Test
    void delete_byAnotherNaturalist_isRefusedCountedAndDeletesNothing() {
        assertThatThrownBy(() -> command.delete(DELIA, TestEcologyIdentifiers.Watches.BorageBees.id))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyWatchCommandImpl.delete.ownedByViewer")).hasSize(1);
        assertThat(query.watches().getByName(TestEcologyIdentifiers.Watches.BorageBees.id)).isPresent();
    }

    @Test
    void delete_missingId_isRefusedAndCounted() {
        assertThatThrownBy(() -> command.delete(PATRICK, TestEcologyIdentifiers.NotFound.watch))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyWatchCommandImpl.delete.entryFound")).hasSize(1);
    }

    @Test
    void delete_linkedByAStory_leavesTheStoryWithThatLinkRemoved() {
        WatchId id = TestEcologyIdentifiers.Watches.BorageBees.id;
        assertThat(query.stories().getByName(TestEcologyIdentifiers.Stories.BorageAfternoon.id).orElseThrow()
                .watches()).contains(id);

        command.delete(PATRICK, id);

        assertThat(query.watches().getByName(id)).isEmpty();
        Story afternoon = query.stories().getByName(TestEcologyIdentifiers.Stories.BorageAfternoon.id).orElseThrow();
        assertThat(afternoon.watches()).containsExactly(TestEcologyIdentifiers.Watches.PipevineEmpty.id);
    }

    @Test
    void correctById_appliesTheChangeToTheStoredWatch() {
        WatchId id = TestEcologyIdentifiers.Watches.BorageBees.id;

        command.correct(PATRICK, id, stored -> stored.withNotes("Counted twice."));

        assertThat(query.watches().getByName(id).orElseThrow().notes()).isEqualTo("Counted twice.");
    }

    @Test
    void correctById_byAnotherNaturalistOrForAMissingId_isRefusedAndCounted() {
        WatchId id = TestEcologyIdentifiers.Watches.BorageBees.id;

        assertThatThrownBy(() -> command.correct(DELIA, id, stored -> stored.withNotes("Not yours.")))
                .isInstanceOf(EntryNotFoundException.class);
        assertThatThrownBy(() -> command.correct(PATRICK, TestEcologyIdentifiers.NotFound.watch,
                stored -> stored.withNotes("Nothing here.")))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyWatchCommandImpl.correct.ownedByViewer")).hasSize(1);
        assertThat(nte.counts().violations("EcologyWatchCommandImpl.correct.entryFound")).hasSize(1);
    }

    @Test
    void correctById_aChangeThatMovesTheId_isRefusedCountedAndWritesNothing() {
        WatchId id = TestEcologyIdentifiers.Watches.BorageBees.id;
        Watch original = query.watches().getByName(id).orElseThrow();

        assertThatThrownBy(() -> command.correct(PATRICK, id, stored -> new Watch(WatchId.create(),
                stored.observedBy(), stored.target(), stored.startedOn(), stored.duration(), stored.found(),
                stored.zone(), stored.subZone(), stored.area(), "Moved.")))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyWatchCommandImpl.correct.idUnchanged")).hasSize(1);
        assertThat(query.watches().getByName(id).orElseThrow()).isEqualTo(original);
    }
}
