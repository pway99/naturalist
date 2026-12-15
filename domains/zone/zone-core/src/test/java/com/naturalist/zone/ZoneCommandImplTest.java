package com.naturalist.zone;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.ImageStore;
import com.naturalist.test.context.Fake;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

class ZoneCommandImplTest {

    private static final NaturalistName PATRICK = TestEcologyIdentifiers.Naturalists.Patrick.name;
    private static final NaturalistName DELIA = TestEcologyIdentifiers.Naturalists.Delia.name;

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Fake
    ImageStore imageStore = new ZoneRecordingImageStore("zone-command");

    @Wired
    ZoneCommand command;

    @Wired
    ZoneQuery query;

    private ZoneInfo stored(ZoneId id) {
        return query.info().findByNameSet(Set.of(id)).stream().findFirst().orElseThrow();
    }

    @Test
    void add_startsPrivate_ownedByCaller_andIsVisibleOnlyToThem() {
        ZoneId id = command.add(PATRICK, ZoneName.of("Greenhouse"), ZoneType.CONTAINER);

        ZoneInfo added = stored(id);
        assertThat(added.sharing()).isEqualTo(ZoneSharing.PRIVATE);
        assertThat(added.owner()).isEqualTo(PATRICK);
        assertThat(added.name()).isEqualTo(ZoneName.of("Greenhouse"));
        assertThat(query.info().visibleTo(PATRICK).stream()).extracting(ZoneInfo::id).contains(id);
        assertThat(query.info().visibleTo(DELIA).stream()).extracting(ZoneInfo::id).doesNotContain(id);
    }

    @Test
    void add_nameTheOwnerUses_isRefused() {
        assertThatThrownBy(() -> command.add(PATRICK, ZoneName.of("Backyard"), ZoneType.BORDER))
                .isInstanceOf(ZoneNameTakenException.class);
    }

    @Test
    void add_nameTheOwnerUsesInAnotherCase_isRefused() {
        assertThatThrownBy(() -> command.add(PATRICK, ZoneName.of("backyard"), ZoneType.BORDER))
                .isInstanceOf(ZoneNameTakenException.class);
    }

    @Test
    void add_nameAnotherOwnerUses_isAccepted() {
        ZoneId id = command.add(DELIA, ZoneName.of("Backyard"), ZoneType.BORDER);

        assertThat(stored(id).owner()).isEqualTo(DELIA);
    }

    @Test
    void rename_byOwner_changesNameKeepsId() {
        command.rename(PATRICK, TestZoneIdentifiers.Zone.Box1.id, ZoneName.of("Box One"));

        ZoneInfo renamed = stored(TestZoneIdentifiers.Zone.Box1.id);
        assertThat(renamed.name()).isEqualTo(ZoneName.of("Box One"));
        assertThat(renamed.id()).isEqualTo(TestZoneIdentifiers.Zone.Box1.id);
    }

    @Test
    void rename_toOwnName_isRefused() {
        assertThatThrownBy(() -> command.rename(PATRICK, TestZoneIdentifiers.Zone.Box1.id, ZoneName.of("Backyard")))
                .isInstanceOf(ZoneNameTakenException.class);
    }

    @Test
    void rename_changingOnlyTheCase_keepsTheNewCase() {
        command.rename(PATRICK, TestZoneIdentifiers.Zone.Box1.id, ZoneName.of("BOX 1"));

        assertThat(stored(TestZoneIdentifiers.Zone.Box1.id).name()).isEqualTo(ZoneName.of("BOX 1"));
    }

    @Test
    void rename_toItsOwnCurrentName_isANoOp() {
        ZoneInfo before = stored(TestZoneIdentifiers.Zone.Box1.id);

        command.rename(PATRICK, TestZoneIdentifiers.Zone.Box1.id, before.name());

        assertThat(stored(TestZoneIdentifiers.Zone.Box1.id)).isEqualTo(before);
    }

    @Test
    void rename_byOtherNaturalist_isRefused() {
        assertThatThrownBy(() -> command.rename(DELIA, TestZoneIdentifiers.Zone.Box1.id, ZoneName.of("Mine")))
                .isInstanceOf(NotZoneOwnerException.class);
    }

    @Test
    void rename_ofMissingZone_isRefusedAsNotOwner() {
        assertThatThrownBy(() -> command.rename(PATRICK, ZoneId.create(), ZoneName.of("Nowhere")))
                .isInstanceOf(NotZoneOwnerException.class);
    }

    @Test
    void missingZone_andStrangersZone_areRefusedWithTheSameMessage() {
        String missing = catchThrowable(() -> command.share(PATRICK, ZoneId.create(), ZoneSharing.EVERYONE))
                .getMessage();
        String strangers = catchThrowable(
                () -> command.share(PATRICK, TestZoneIdentifiers.Zone.DeliaPond.id, ZoneSharing.EVERYONE))
                .getMessage();

        assertThat(missing).isEqualTo(strangers);
    }

    @Test
    void changeType_byOwner() {
        command.changeType(PATRICK, TestZoneIdentifiers.Zone.Box1.id, ZoneType.ORCHARD);

        assertThat(stored(TestZoneIdentifiers.Zone.Box1.id).type()).isEqualTo(ZoneType.ORCHARD);
    }

    @Test
    void changeType_byOther_isRefused() {
        assertThatThrownBy(() -> command.changeType(DELIA, TestZoneIdentifiers.Zone.Box1.id, ZoneType.ORCHARD))
                .isInstanceOf(NotZoneOwnerException.class);
    }

    @Test
    void share_everyone_thenPrivate() {
        ZoneId id = TestZoneIdentifiers.Zone.DeliaPond.id;

        command.share(DELIA, id, ZoneSharing.EVERYONE);
        assertThat(query.info().visibleTo(PATRICK).stream()).extracting(ZoneInfo::id).contains(id);

        command.share(DELIA, id, ZoneSharing.PRIVATE);
        assertThat(query.info().visibleTo(PATRICK).stream()).extracting(ZoneInfo::id).doesNotContain(id);
    }

    @Test
    void share_byOther_isRefused() {
        assertThatThrownBy(() -> command.share(PATRICK, TestZoneIdentifiers.Zone.DeliaPond.id, ZoneSharing.EVERYONE))
                .isInstanceOf(NotZoneOwnerException.class);
    }

    @Test
    void nullArguments_areRefusedAndCounted() {
        assertThatThrownBy(() -> command.add(null, ZoneName.of("X"), ZoneType.BORDER))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("owner");
        assertThatThrownBy(() -> command.add(PATRICK, null, ZoneType.BORDER))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("name");
        assertThatThrownBy(() -> command.add(PATRICK, ZoneName.of("X"), null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("type");
        assertThatThrownBy(() -> command.rename(PATRICK, null, ZoneName.of("X")))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("zone");
        assertThatThrownBy(() -> command.changeType(PATRICK, TestZoneIdentifiers.Zone.Box1.id, null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("type");
        assertThatThrownBy(() -> command.share(PATRICK, TestZoneIdentifiers.Zone.Box1.id, null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("sharing");
        assertThat(nte.counts().violationsUnder("ZoneCommandImpl.add")).hasSize(3);
        assertThat(nte.counts().violationsUnder("ZoneCommandImpl.rename")).isNotEmpty();
        assertThat(nte.counts().violationsUnder("ZoneCommandImpl.changeType")).isNotEmpty();
        assertThat(nte.counts().violationsUnder("ZoneCommandImpl.share")).isNotEmpty();
    }
}
