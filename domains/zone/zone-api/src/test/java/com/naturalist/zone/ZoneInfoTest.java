package com.naturalist.zone;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A zone belongs to one naturalist and is shared at one level: the owner always sees it, anyone sees an
 * {@code EVERYONE} zone, and a {@code PRIVATE} zone is the owner's alone.
 */
class ZoneInfoTest {

    private static final Observer observer = Observer.forClass(ZoneInfoTest.class);
    private static final NaturalistName OWNER = NaturalistName.of("patrick-way");
    private static final NaturalistName OTHER = NaturalistName.of("delia-durrell");

    @Test
    void visibleTo_owner_isTrue() {
        assertThat(zone(ZoneSharing.PRIVATE).visibleTo(OWNER)).isTrue();
    }

    @Test
    void visibleTo_otherNaturalist_privateZone_isFalse() {
        assertThat(zone(ZoneSharing.PRIVATE).visibleTo(OTHER)).isFalse();
    }

    @Test
    void visibleTo_otherNaturalist_everyone_isTrue() {
        assertThat(zone(ZoneSharing.EVERYONE).visibleTo(OTHER)).isTrue();
    }

    @Test
    void visibleTo_aMissingNaturalistOrOwner_isRefused_notAnNpe() {
        assertThatThrownBy(() -> zone(ZoneSharing.PRIVATE).visibleTo(null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("naturalist");
        ZoneInfo ownerless = new ZoneInfo(ZoneId.create(), ZoneName.of("Backyard"), ZoneType.IN_GROUND_BED, null,
                ZoneSharing.PRIVATE);
        assertThatThrownBy(() -> ownerless.visibleTo(OTHER))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("owner");
    }

    @Test
    void withers_changeOnlyTheirComponent() {
        ZoneInfo zone = zone(ZoneSharing.PRIVATE);

        assertThat(zone.withName(ZoneName.of("Pond")))
                .isEqualTo(new ZoneInfo(zone.id(), ZoneName.of("Pond"), ZoneType.IN_GROUND_BED, OWNER, ZoneSharing.PRIVATE));
        assertThat(zone.withType(ZoneType.CONTAINER))
                .isEqualTo(new ZoneInfo(zone.id(), zone.name(), ZoneType.CONTAINER, OWNER, ZoneSharing.PRIVATE));
        assertThat(zone.withSharing(ZoneSharing.EVERYONE))
                .isEqualTo(new ZoneInfo(zone.id(), zone.name(), ZoneType.IN_GROUND_BED, OWNER, ZoneSharing.EVERYONE));
    }

    @Test
    void invariants_requireOwnerSharingAndType() {
        MethodObserver methodObserver = observer.forMethod("invariants_requireOwnerSharingAndType");
        ZoneId id = ZoneId.create();
        ZoneName name = ZoneName.of("Backyard");

        assertThat(violations(methodObserver, new ZoneInfo(id, name, ZoneType.IN_GROUND_BED, OWNER, ZoneSharing.PRIVATE)))
                .isEmpty();
        assertThat(violations(methodObserver, new ZoneInfo(id, name, ZoneType.IN_GROUND_BED, null, ZoneSharing.PRIVATE)))
                .anyMatch(v -> v.contains("owner"));
        assertThat(violations(methodObserver, new ZoneInfo(id, name, ZoneType.IN_GROUND_BED, OWNER, null)))
                .anyMatch(v -> v.contains("sharing"));
        assertThat(violations(methodObserver, new ZoneInfo(id, name, null, OWNER, ZoneSharing.PRIVATE)))
                .anyMatch(v -> v.contains("type"));
    }

    private static ZoneInfo zone(ZoneSharing sharing) {
        return new ZoneInfo(ZoneId.create(), ZoneName.of("Backyard"), ZoneType.IN_GROUND_BED, OWNER, sharing);
    }

    private static Set<String> violations(MethodObserver methodObserver, ZoneInfo zone) {
        return methodObserver.observable(zone, "zone")
                .violationNamesRemovingPrefix(methodObserver.observationPoint());
    }
}
