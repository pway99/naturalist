package com.naturalist.plants;

import com.naturalist.clades.CladeName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.library.CladeRegion;
import com.naturalist.library.CladeStep;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class PlantCladeTrailTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    private static final CladeStep ANGIOSPERMS = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("angiosperms"),
            "Angiosperms", null, null, Optional.empty(), CladeRegion.PLANT, null, List.of());
    private static final CladeStep MAGNOLIIDS = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("magnoliids"),
            "Magnoliids", null, null, Optional.empty(), CladeRegion.PLANT, null, List.of());

    private final PlantCladeTrail trail = new PlantCladeTrail(List.of(ANGIOSPERMS),
            List.of(),
            Map.of(CladeName.of("angiosperms"), List.of(MAGNOLIIDS)), null);

    @Test
    void narrowerOf_aNamedStep_isItsChildClades() {
        assertThat(trail.narrowerOf(ANGIOSPERMS)).containsExactly(MAGNOLIIDS);
    }

    @Test
    void narrowerOf_aStepOffTheTrail_isNone() {
        assertThat(trail.narrowerOf(MAGNOLIIDS)).isEmpty();
    }

    @Test
    void narrowerOf_anEolNode_isNone() {
        CladeStep eolNode = CladeStep.of(CladeStep.Kind.EOL_NODE, null, "Mesangiospermae", null, null, Optional.empty(),
                CladeRegion.PLANT, null, List.of());

        assertThat(trail.narrowerOf(eolNode)).isEmpty();
        assertThat(nte.counts().violations("PlantCladeTrail.narrowerOf.step")).isEmpty();
    }

    @Test
    void narrowerOf_aMalformedStep_isNone_andIsCounted() {
        CladeStep malformed = CladeStep.of(CladeStep.Kind.BOOKMARK, null, "Angiosperms", null, null, Optional.empty(),
                CladeRegion.PLANT, null, List.of());

        assertThat(trail.narrowerOf(malformed)).isEmpty();
        assertThat(nte.counts().violationsUnder("PlantCladeTrail.narrowerOf.step")).isNotEmpty();
    }

    @Test
    void isCurrent_isTheStepNamingTheCurrentClade() {
        PlantCladeTrail onMagnoliids = new PlantCladeTrail(List.of(ANGIOSPERMS, MAGNOLIIDS), List.of(), Map.of(),
                CladeName.of("magnoliids"));

        assertThat(onMagnoliids.isCurrent(MAGNOLIIDS)).isTrue();
        assertThat(onMagnoliids.isCurrent(ANGIOSPERMS)).isFalse();
        assertThat(trail.isCurrent(ANGIOSPERMS)).isFalse();
    }

    @Test
    void none_isEmpty() {
        assertThat(PlantCladeTrail.none().isEmpty()).isTrue();
        assertThat(trail.isEmpty()).isFalse();
    }
}
