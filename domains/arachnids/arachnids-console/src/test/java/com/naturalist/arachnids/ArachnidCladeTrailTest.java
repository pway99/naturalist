package com.naturalist.arachnids;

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

class ArachnidCladeTrailTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    private static final CladeStep ARTHROPODA = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("arthropoda"),
            "Arthropoda", null, null, Optional.empty(), CladeRegion.ANIMAL, null, List.of());
    private static final CladeStep ARACHNIDA = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("arachnida"),
            "Arachnida", null, null, Optional.empty(), CladeRegion.ARACHNID, null, List.of());

    private final ArachnidCladeTrail trail = new ArachnidCladeTrail(List.of(ARTHROPODA),
            List.of(),
            Map.of(CladeName.of("arthropoda"), List.of(ARACHNIDA)), null);

    @Test
    void narrowerOf_aNamedStep_isItsChildClades() {
        assertThat(trail.narrowerOf(ARTHROPODA)).containsExactly(ARACHNIDA);
    }

    @Test
    void narrowerOf_aStepOffTheTrail_isNone() {
        assertThat(trail.narrowerOf(ARACHNIDA)).isEmpty();
    }

    @Test
    void narrowerOf_anEolNode_isNone() {
        CladeStep eolNode = CladeStep.of(CladeStep.Kind.EOL_NODE, null, "Chelicerata", null, null, Optional.empty(),
                CladeRegion.ANIMAL, null, List.of());

        assertThat(trail.narrowerOf(eolNode)).isEmpty();
        assertThat(nte.counts().violations("ArachnidCladeTrail.narrowerOf.step")).isEmpty();
    }

    @Test
    void narrowerOf_aMalformedStep_isNone_andIsCounted() {
        CladeStep malformed = CladeStep.of(CladeStep.Kind.BOOKMARK, null, "Arthropoda", null, null, Optional.empty(),
                CladeRegion.ANIMAL, null, List.of());

        assertThat(trail.narrowerOf(malformed)).isEmpty();
        assertThat(nte.counts().violationsUnder("ArachnidCladeTrail.narrowerOf.step")).isNotEmpty();
    }

    @Test
    void isCurrent_isTheStepNamingTheCurrentClade() {
        ArachnidCladeTrail onArachnida = new ArachnidCladeTrail(List.of(ARTHROPODA, ARACHNIDA), List.of(), Map.of(),
                CladeName.of("arachnida"));

        assertThat(onArachnida.isCurrent(ARACHNIDA)).isTrue();
        assertThat(onArachnida.isCurrent(ARTHROPODA)).isFalse();
        assertThat(trail.isCurrent(ARTHROPODA)).isFalse();
    }

    @Test
    void none_isEmpty() {
        assertThat(ArachnidCladeTrail.none().isEmpty()).isTrue();
        assertThat(trail.isEmpty()).isFalse();
    }
}
