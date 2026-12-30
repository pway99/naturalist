package com.naturalist.ecology.journal;

import com.naturalist.catalog.Catalog;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.resilience.Resilience;
import com.naturalist.test.TestDirectories;
import com.naturalist.test.context.Fake;
import com.naturalist.test.context.Wired;
import com.naturalist.zone.TestZoneIdentifiers;
import com.naturalist.zone.ZoneCommand;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.ZoneSharing;
import com.naturalist.zone.subzone.SubZoneName;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EcologyStakeoutCommandImplTest {

    private static final NaturalistName PATRICK = TestEcologyIdentifiers.Naturalists.Patrick.name;
    private static final NaturalistName DELIA = TestEcologyIdentifiers.Naturalists.Delia.name;
    private static final Instant WHEN = Instant.parse("2026-06-01T10:00:00Z");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    private final AtomicInteger catalogueAsks = new AtomicInteger();

    @Fake
    Catalog catalog = counting(EcologyTestCatalog.create(), catalogueAsks);
    @Fake
    ImageStore imageStore = new FilesystemImageStore(newImageRoot(), Resilience.noOp());
    @Wired
    JournalCommand.StakeoutCommand command;
    @Wired
    JournalQuery query;
    @Wired
    ZoneCommand zoneCommand;

    private static Path newImageRoot() {
        try {
            return TestDirectories.create("ecology-stakeout-command");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static StakeoutInfo info(NaturalistName naturalist, @Nullable ZoneId zone, @Nullable SubZoneName subZone) {
        return StakeoutInfo.of(naturalist, new Participant(EcologyFixtureRefs.BORAGE, null, null), WHEN,
                Duration.ofMinutes(10), zone, subZone, null, null);
    }

    private static Catalog counting(Catalog target, AtomicInteger asks) {
        return (Catalog) Proxy.newProxyInstance(Catalog.class.getClassLoader(), new Class<?>[]{Catalog.class},
                (proxy, called, args) -> {
                    asks.incrementAndGet();
                    try {
                        return called.invoke(target, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    private static StakeoutInfo zoneInfo(NaturalistName naturalist, ZoneId zone) {
        return StakeoutInfo.ofZone(naturalist, WHEN, Duration.ofMinutes(10), zone, null, null);
    }

    /** A recorded stakeout of the backyard with one find in words only. */
    private StakeoutId recordedZoneStakeout() {
        StakeoutInfo info = zoneInfo(PATRICK, TestZoneIdentifiers.Zone.Backyard.id);
        return command.record(PATRICK, Stakeout.of(info, List.of(
                StakeoutFind.spotted(info.id(), null, "tiny green beetle", LookedWhere.UNDER_A_LEAF, 2))));
    }

    private Stakeout stored(StakeoutId id) {
        return query.stakeouts().forNaturalistAndId(PATRICK, id).orElseThrow();
    }

    @Test
    void record_storesTheStakeoutForTheNaturalist_andAnEmptyListOfFindsIsData() {
        StakeoutId id = command.record(PATRICK, Stakeout.of(
                info(PATRICK, TestZoneIdentifiers.Zone.Backyard.id, SubZoneName.of("backyard-north")), List.of()));

        Stakeout stored = stored(id);
        assertThat(stored.observedBy()).isEqualTo(PATRICK);
        assertThat(stored.finds()).isEmpty();
        assertThat(stored.duration()).isEqualTo(Duration.ofMinutes(10));
    }

    @Test
    void record_storesTheInfoAndItsFindsAsAUnit_andBlankNotesAsNone() {
        StakeoutInfo info = info(PATRICK, null, null).withNotes("  ");
        List<StakeoutFind> finds = List.of(
                StakeoutFind.of(info.id(), EcologyFixtureRefs.HONEY_BEE, InteractionKind.NECTAR_FROM, 3),
                StakeoutFind.of(info.id(), EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, InteractionKind.VISITS, 1));

        StakeoutId id = command.record(PATRICK, Stakeout.of(info, finds));

        assertThat(id).isEqualTo(info.id());
        assertThat(stored(id).finds()).containsExactlyElementsOf(finds);
        assertThat(stored(id).notes()).isNull();
    }

    @Test
    void record_anotherNaturalistsStakeout_isRefusedAndStoresNothing() {
        StakeoutInfo info = info(DELIA, null, null);

        assertThatThrownBy(() -> command.record(PATRICK, Stakeout.of(info, List.of())))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("recordedByObserver");

        assertThat(query.stakeouts().forNaturalistAndId(DELIA, info.id())).isEmpty();
    }

    @Test
    void record_uncataloguedFind_isRefusedCountedAndStoresNothing() {
        StakeoutInfo info = info(PATRICK, null, null);
        assertThatThrownBy(() -> command.record(PATRICK, Stakeout.of(info,
                List.of(StakeoutFind.of(info.id(), EcologyFixtureRefs.WHITE_CLOVER, InteractionKind.VISITS, 1)))))
                .isInstanceOf(UnknownParticipantException.class);

        assertThat(query.stakeouts().forNaturalistAndId(PATRICK, info.id())).isEmpty();

        assertThat(nte.counts().violations("EcologyStakeoutCommandImpl.record.participantsCatalogued")).hasSize(1);
    }

    @Test
    void record_unknownZone_isRefusedAndCounted() {
        assertThatThrownBy(() -> command.record(PATRICK, Stakeout.of(
                info(PATRICK, TestZoneIdentifiers.Zone.NotFound.id, null), List.of())))
                .isInstanceOf(UnknownZoneException.class);

        assertThat(nte.counts().violations("EcologyStakeoutCommandImpl.record.zoneExists")).hasSize(1);
    }

    @Test
    void record_subZoneOutsideItsZone_isRefusedAndCounted() {
        assertThatThrownBy(() -> command.record(PATRICK, Stakeout.of(
                info(PATRICK, TestZoneIdentifiers.Zone.Box1.id, SubZoneName.of("backyard-north")), List.of())))
                .isInstanceOf(UnknownZoneException.class);

        assertThat(nte.counts().violations("EcologyStakeoutCommandImpl.record.subZoneInZone")).hasSize(1);
    }

    @Test
    void correct_changesTheStoredStakeout() {
        Stakeout original = stored(TestEcologyIdentifiers.Stakeouts.BorageBees.id);

        command.correct(PATRICK, original.withInfo(original.info().withNotes("Counted again.")));

        assertThat(stored(original.id()).notes()).isEqualTo("Counted again.");
    }

    @Test
    void correct_byAnotherNaturalist_isRefusedCountedAndChangesNothing() {
        Stakeout original = stored(TestEcologyIdentifiers.Stakeouts.BorageBees.id);

        assertThatThrownBy(() -> command.correct(DELIA, original.withInfo(original.info().withNotes("Not yours."))))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyStakeoutCommandImpl.correct.ownedByViewer")).hasSize(1);
        assertThat(stored(original.id())).isEqualTo(original);
    }

    @Test
    void correct_missingId_isRefusedAndCounted() {
        Stakeout original = stored(TestEcologyIdentifiers.Stakeouts.BorageBees.id);
        StakeoutInfo moved = new StakeoutInfo(TestEcologyIdentifiers.NotFound.stakeout, PATRICK, original.target(),
                original.startedOn(), original.duration(), null, null, null, null);
        Stakeout missing = Stakeout.of(moved, List.of());

        assertThatThrownBy(() -> command.correct(PATRICK, missing)).isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyStakeoutCommandImpl.correct.entryFound")).hasSize(1);
    }

    @Test
    void delete_byAnotherNaturalist_isRefusedCountedAndDeletesNothing() {
        assertThatThrownBy(() -> command.delete(DELIA, TestEcologyIdentifiers.Stakeouts.BorageBees.id))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyStakeoutCommandImpl.delete.ownedByViewer")).hasSize(1);
        assertThat(query.stakeouts().forNaturalistAndId(PATRICK, TestEcologyIdentifiers.Stakeouts.BorageBees.id))
                .isPresent();
    }

    @Test
    void delete_missingId_isRefusedAndCounted() {
        assertThatThrownBy(() -> command.delete(PATRICK, TestEcologyIdentifiers.NotFound.stakeout))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyStakeoutCommandImpl.delete.entryFound")).hasSize(1);
    }

    @Test
    void delete_linkedByAStory_leavesTheStoryWithThatLinkRemoved() {
        StakeoutId id = TestEcologyIdentifiers.Stakeouts.BorageBees.id;
        assertThat(query.stories().getByName(TestEcologyIdentifiers.Stories.BorageAfternoon.id).orElseThrow()
                .stakeouts()).contains(id);

        command.delete(PATRICK, id);

        assertThat(query.stakeouts().forNaturalistAndId(PATRICK, id)).isEmpty();
        Story afternoon = query.stories().getByName(TestEcologyIdentifiers.Stories.BorageAfternoon.id).orElseThrow();
        assertThat(afternoon.stakeouts()).containsExactly(TestEcologyIdentifiers.Stakeouts.PipevineEmpty.id);
    }

    @Test
    void correctById_appliesTheChangeToTheStoredStakeout() {
        StakeoutId id = TestEcologyIdentifiers.Stakeouts.BorageBees.id;

        command.correct(PATRICK, id, stored -> stored.withInfo(stored.info().withNotes("Counted twice.")));

        assertThat(stored(id).notes()).isEqualTo("Counted twice.");
    }

    @Test
    void correctById_byAnotherNaturalistOrForAMissingId_isRefusedAndCounted() {
        StakeoutId id = TestEcologyIdentifiers.Stakeouts.BorageBees.id;

        assertThatThrownBy(() -> command.correct(DELIA, id,
                stored -> stored.withInfo(stored.info().withNotes("Not yours."))))
                .isInstanceOf(EntryNotFoundException.class);
        assertThatThrownBy(() -> command.correct(PATRICK, TestEcologyIdentifiers.NotFound.stakeout,
                stored -> stored.withInfo(stored.info().withNotes("Nothing here."))))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyStakeoutCommandImpl.correct.ownedByViewer")).hasSize(1);
        assertThat(nte.counts().violations("EcologyStakeoutCommandImpl.correct.entryFound")).hasSize(1);
    }

    @Test
    void correctById_aChangeThatMovesTheId_isRefusedCountedAndWritesNothing() {
        StakeoutId id = TestEcologyIdentifiers.Stakeouts.BorageBees.id;
        Stakeout original = stored(id);

        assertThatThrownBy(() -> command.correct(PATRICK, id, stored -> Stakeout.of(new StakeoutInfo(StakeoutId.create(),
                stored.observedBy(), stored.target(), stored.startedOn(), stored.duration(), stored.zone(),
                stored.subZone(), stored.area(), "Moved."), List.of())))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(nte.counts().violations("EcologyStakeoutCommandImpl.correct.idUnchanged")).hasSize(1);
        assertThat(stored(id)).isEqualTo(original);
    }

    @Test
    void correctById_replacesTheFindsAsAUnit() {
        StakeoutId id = TestEcologyIdentifiers.Stakeouts.BorageBees.id;
        StakeoutFind pollen = StakeoutFind.of(id, EcologyFixtureRefs.HONEY_BEE, InteractionKind.POLLEN_FROM, 6);

        command.correct(PATRICK, id, stored -> stored.withFinds(List.of(pollen)));

        assertThat(stored(id).finds()).containsExactly(pollen);
    }

    @Test
    void delete_removesTheStakeoutsFindsWithIt() {
        StakeoutId id = TestEcologyIdentifiers.Stakeouts.PipevineEggs.id;
        assertThat(stored(id).finds()).isNotEmpty();

        command.delete(PATRICK, id);

        assertThat(query.stakeouts().forNaturalistAndId(PATRICK, id)).isEmpty();
        assertThat(nte.getNamed(EcologyStakeoutFindTestEntitySource.class).entityStream())
                .noneMatch(find -> find.stakeoutId().equals(id));
    }

    @Test
    void delete_aStoredStakeoutWithTwoFindsOfOneSubjectAndKind_stillDeletesIt() {
        StakeoutId id = TestEcologyIdentifiers.Stakeouts.PipevineEggs.id;
        StakeoutFind existing = stored(id).finds().get(0);
        EcologyStakeoutFindTestEntitySource finds = nte.getNamed(EcologyStakeoutFindTestEntitySource.class);
        Found.Visitor visitor = (Found.Visitor) existing.found();
        finds.insert(StakeoutFind.of(id, visitor.subject(), visitor.kind(), visitor.count()));
        assertThat(stored(id).finds())
                .filteredOn(find -> find.subject().equals(visitor.subject())
                        && ((Found.Visitor) find.found()).kind() == visitor.kind())
                .hasSize(2);

        command.delete(PATRICK, id);

        assertThat(query.stakeouts().forNaturalistAndId(PATRICK, id)).isEmpty();
        assertThat(finds.entityStream()).noneMatch(find -> find.stakeoutId().equals(id));
    }

    @Test
    void record_inAnotherNaturalistsPrivateZone_isRefusedAsUnknown() {
        assertThatThrownBy(() -> command.record(PATRICK, Stakeout.of(
                info(PATRICK, TestZoneIdentifiers.Zone.DeliaPond.id, null), List.of())))
                .isInstanceOf(UnknownZoneException.class);

        assertThat(nte.counts().violations("EcologyStakeoutCommandImpl.record.zoneExists")).hasSize(1);
    }

    @Test
    void record_inAZoneSharedWithEveryone_isAccepted() {
        zoneCommand.share(DELIA, TestZoneIdentifiers.Zone.DeliaPond.id, ZoneSharing.EVERYONE);

        StakeoutId id = command.record(PATRICK, Stakeout.of(
                info(PATRICK, TestZoneIdentifiers.Zone.DeliaPond.id, null), List.of()));

        assertThat(stored(id).zone()).isEqualTo(TestZoneIdentifiers.Zone.DeliaPond.id);
    }

    @Test
    void update_keepingAZoneNoLongerShared_saves() {
        zoneCommand.share(DELIA, TestZoneIdentifiers.Zone.DeliaPond.id, ZoneSharing.EVERYONE);
        StakeoutId id = command.record(PATRICK, Stakeout.of(
                info(PATRICK, TestZoneIdentifiers.Zone.DeliaPond.id, null), List.of()));
        zoneCommand.share(DELIA, TestZoneIdentifiers.Zone.DeliaPond.id, ZoneSharing.PRIVATE);

        command.correct(PATRICK, id, kept -> kept.withInfo(kept.info().withNotes("Still there.")));

        assertThat(stored(id).notes()).isEqualTo("Still there.");
        assertThat(stored(id).zone()).isEqualTo(TestZoneIdentifiers.Zone.DeliaPond.id);
    }

    @Test
    void update_movingToAPrivateZone_isRefused() {
        StakeoutId id = TestEcologyIdentifiers.Stakeouts.BorageBees.id;

        assertThatThrownBy(() -> command.correct(PATRICK, id,
                moved -> moved.withInfo(moved.info().withZone(TestZoneIdentifiers.Zone.DeliaPond.id))))
                .isInstanceOf(UnknownZoneException.class);

        assertThat(stored(id).zone()).isNotEqualTo(TestZoneIdentifiers.Zone.DeliaPond.id);
    }

    @Test
    void record_aZoneStakeout_storesItsFinds() {
        StakeoutInfo info = zoneInfo(PATRICK, TestZoneIdentifiers.Zone.Backyard.id);
        List<StakeoutFind> finds = List.of(
                StakeoutFind.spotted(info.id(), EcologyFixtureRefs.HONEY_BEE, "on the flowers", LookedWhere.ON_A_PLANT, 3),
                StakeoutFind.spotted(info.id(), null, "tiny green beetle", LookedWhere.UNDER_A_LEAF, null));

        StakeoutId id = command.record(PATRICK, Stakeout.of(info, finds));

        assertThat(stored(id).target()).isEqualTo(new StakeoutTarget.OfZone());
        assertThat(stored(id).zone()).isEqualTo(TestZoneIdentifiers.Zone.Backyard.id);
        assertThat(stored(id).finds()).containsExactlyElementsOf(finds);
    }

    @Test
    void record_anEmptyZoneStakeout_isKept() {
        StakeoutId id = command.record(PATRICK, Stakeout.of(
                zoneInfo(PATRICK, TestZoneIdentifiers.Zone.Backyard.id), List.of()));

        assertThat(stored(id).target()).isEqualTo(new StakeoutTarget.OfZone());
        assertThat(stored(id).finds()).isEmpty();
    }

    @Test
    void record_inAZoneTheNaturalistMayNotUse_throwsUnknownZone() {
        StakeoutInfo info = zoneInfo(PATRICK, TestZoneIdentifiers.Zone.DeliaPond.id);

        assertThatThrownBy(() -> command.record(PATRICK, Stakeout.of(info, List.of())))
                .isInstanceOf(UnknownZoneException.class);

        assertThat(query.stakeouts().forNaturalistAndId(PATRICK, info.id())).isEmpty();
        assertThat(nte.counts().violations("EcologyStakeoutCommandImpl.record.zoneExists")).hasSize(1);
    }

    @Test
    void record_spottingAnOrganismNotInTheCatalogue_throwsUnknownParticipant() {
        StakeoutInfo info = zoneInfo(PATRICK, TestZoneIdentifiers.Zone.Backyard.id);

        assertThatThrownBy(() -> command.record(PATRICK, Stakeout.of(info, List.of(
                StakeoutFind.spotted(info.id(), EcologyFixtureRefs.WHITE_CLOVER, null, null, 1)))))
                .isInstanceOf(UnknownParticipantException.class);

        assertThat(query.stakeouts().forNaturalistAndId(PATRICK, info.id())).isEmpty();
        assertThat(nte.counts().violations("EcologyStakeoutCommandImpl.record.participantsCatalogued")).hasSize(1);
    }

    @Test
    void record_findsInWordsOnly_asksTheCatalogueNothing() {
        recordedZoneStakeout();

        assertThat(catalogueAsks).hasValue(0);
    }

    @Test
    void correct_namingAFind_keepsItsWords() {
        StakeoutId id = recordedZoneStakeout();
        StakeoutFind find = stored(id).finds().get(0);
        StakeoutFind named = new StakeoutFind(find.id(), id, new Found.Spotted(EcologyFixtureRefs.HONEY_BEE,
                "tiny green beetle", LookedWhere.UNDER_A_LEAF, 2));

        command.correct(PATRICK, id, kept -> kept.withFinds(List.of(named)));

        assertThat(stored(id).finds()).containsExactly(named);
    }

    @Test
    void correct_aZoneNoLongerShared_isAccepted() {
        zoneCommand.share(DELIA, TestZoneIdentifiers.Zone.DeliaPond.id, ZoneSharing.EVERYONE);
        StakeoutId id = command.record(PATRICK, Stakeout.of(
                zoneInfo(PATRICK, TestZoneIdentifiers.Zone.DeliaPond.id), List.of()));
        zoneCommand.share(DELIA, TestZoneIdentifiers.Zone.DeliaPond.id, ZoneSharing.PRIVATE);
        Stakeout kept = stored(id);

        command.correct(PATRICK, kept.withInfo(kept.info().withNotes("Still there.")));

        assertThat(stored(id).notes()).isEqualTo("Still there.");
        assertThat(stored(id).zone()).isEqualTo(TestZoneIdentifiers.Zone.DeliaPond.id);
    }

    @Test
    void correct_fromAZoneToAnOrganism_isRefused() {
        StakeoutId id = recordedZoneStakeout();
        Stakeout original = stored(id);
        // neither the organism nor the zone is one the naturalist may name: the kind is refused first
        Stakeout turned = Stakeout.of(original.info()
                .withTarget(new StakeoutTarget.OfOrganism(new Participant(EcologyFixtureRefs.WHITE_CLOVER, null, null)))
                .withZone(TestZoneIdentifiers.Zone.DeliaPond.id), List.of());

        assertThatThrownBy(() -> command.correct(PATRICK, turned))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("targetKindUnchanged");
        assertThatThrownBy(() -> command.correct(PATRICK, id, stored -> turned))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("targetKindUnchanged");

        assertThat(stored(id)).isEqualTo(original);
        assertThat(nte.counts().violations("EcologyStakeoutCommandImpl.correct.targetKindUnchanged")).hasSize(2);
        assertThat(nte.counts().violations("EcologyStakeoutCommandImpl.correct.participantsCatalogued")).isEmpty();
        assertThat(nte.counts().violations("EcologyStakeoutCommandImpl.correct.zoneExists")).isEmpty();
    }

    @Test
    void correct_fromAnOrganismToAZone_isRefused() {
        StakeoutId id = TestEcologyIdentifiers.Stakeouts.BorageBees.id;
        Stakeout original = stored(id);
        Stakeout turned = Stakeout.of(original.info().withTarget(new StakeoutTarget.OfZone())
                .withZone(TestZoneIdentifiers.Zone.Backyard.id), List.of());

        assertThatThrownBy(() -> command.correct(PATRICK, turned))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("targetKindUnchanged");
        assertThatThrownBy(() -> command.correct(PATRICK, id, stored -> turned))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("targetKindUnchanged");

        assertThat(stored(id)).isEqualTo(original);
        assertThat(nte.counts().violations("EcologyStakeoutCommandImpl.correct.targetKindUnchanged")).hasSize(2);
    }

    @Test
    void correct_anotherNaturalistsZoneStakeout_throwsEntryNotFound() {
        StakeoutId id = recordedZoneStakeout();
        Stakeout original = stored(id);

        assertThatThrownBy(() -> command.correct(DELIA, original.withInfo(original.info().withNotes("Not yours."))))
                .isInstanceOf(EntryNotFoundException.class);

        assertThat(stored(id)).isEqualTo(original);
    }

    @Test
    void delete_aZoneStakeout_removesItsFinds() {
        StakeoutId id = recordedZoneStakeout();

        command.delete(PATRICK, id);

        assertThat(query.stakeouts().forNaturalistAndId(PATRICK, id)).isEmpty();
        assertThat(nte.getNamed(EcologyStakeoutFindTestEntitySource.class).entityStream())
                .noneMatch(find -> find.stakeoutId().equals(id));
    }
}
