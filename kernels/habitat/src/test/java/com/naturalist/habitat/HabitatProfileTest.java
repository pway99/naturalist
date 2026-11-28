package com.naturalist.habitat;

import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class HabitatProfileTest {

    private static final Observer observer = Observer.forClass(HabitatProfileTest.class);

    @Test
    void profileWithZonesAndLayersIsValid() {
        MethodObserver mo = observer.forMethod("profileWithZonesAndLayersIsValid");
        HabitatProfile profile = new HabitatProfile(Set.of(HabitatZone.CULTIVATED), null, null,
                Set.of(VerticalLayer.HERBACEOUS_LAYER));

        assertThat(mo.observable(profile, "profile").isNotValid()).isFalse();
    }

    @Test
    void emptyZonesViolatesInvariant() {
        MethodObserver mo = observer.forMethod("emptyZonesViolatesInvariant");
        HabitatProfile profile = new HabitatProfile(Set.of(), null, null, null);

        assertThat(mo.observable(profile, "profile").isNotValid()).isTrue();
    }

    @Test
    void unknownZoneReadAsNullViolatesInvariant() {
        MethodObserver mo = observer.forMethod("unknownZoneReadAsNullViolatesInvariant");
        Set<HabitatZone> zones = new HashSet<>();
        zones.add(HabitatZone.CULTIVATED);
        zones.add(null);
        HabitatProfile profile = new HabitatProfile(zones, null, null, null);

        assertThat(mo.observable(profile, "profile").isNotValid()).isTrue();
    }

    @Test
    void unknownLayerReadAsNullViolatesInvariant() {
        MethodObserver mo = observer.forMethod("unknownLayerReadAsNullViolatesInvariant");
        Set<VerticalLayer> layers = new HashSet<>();
        layers.add(null);
        HabitatProfile profile = new HabitatProfile(Set.of(HabitatZone.CULTIVATED), null, null, layers);

        assertThat(mo.observable(profile, "profile").isNotValid()).isTrue();
    }
}
