package com.naturalist.vertebrates;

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

class VertebrateCladeTrailTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    private static final CladeStep ARTHROPODA = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("arthropoda"),
            "Arthropoda", null, null, Optional.empty(), CladeRegion.ANIMAL, null, List.of());
    private static final CladeStep ARACHNIDA = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("vertebratea"),
            "Vertebratea", null, null, Optional.empty(), CladeRegion.ARACHNID, null, List.of());

    private final VertebrateCladeTrail trail = new VertebrateCladeTrail(List.of(ARTHROPODA),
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
        assertThat(nte.counts().violations("VertebrateCladeTrail.narrowerOf.step")).isEmpty();
    }

    @Test
    void narrowerOf_aMalformedStep_isNone_andIsCounted() {
        CladeStep malformed = CladeStep.of(CladeStep.Kind.BOOKMARK, null, "Arthropoda", null, null, Optional.empty(),
                CladeRegion.ANIMAL, null, List.of());

        assertThat(trail.narrowerOf(malformed)).isEmpty();
        assertThat(nte.counts().violationsUnder("VertebrateCladeTrail.narrowerOf.step")).isNotEmpty();
    }

    @Test
    void isCurrent_isTheStepNamingTheCurrentClade() {
        VertebrateCladeTrail onVertebratea = new VertebrateCladeTrail(List.of(ARTHROPODA, ARACHNIDA), List.of(), Map.of(),
                CladeName.of("vertebratea"));

        assertThat(onVertebratea.isCurrent(ARACHNIDA)).isTrue();
        assertThat(onVertebratea.isCurrent(ARTHROPODA)).isFalse();
        assertThat(trail.isCurrent(ARTHROPODA)).isFalse();
    }

    @Test
    void none_isEmpty() {
        assertThat(VertebrateCladeTrail.none().isEmpty()).isTrue();
        assertThat(trail.isEmpty()).isFalse();
    }
}
