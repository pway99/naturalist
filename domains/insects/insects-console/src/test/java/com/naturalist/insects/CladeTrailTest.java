package com.naturalist.insects;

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

class CladeTrailTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    private static final CladeStep INSECTA = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("insecta"), "Insecta",
            null, null, Optional.empty(), CladeRegion.ANIMAL, null, List.of());
    private static final CladeStep HOLOMETABOLA = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("holometabola"),
            "Holometabola", null, null, Optional.empty(), CladeRegion.ANIMAL, null, List.of());

    private final CladeTrail trail = new CladeTrail(List.of(INSECTA),
            Map.of(CladeName.of("insecta"), List.of(HOLOMETABOLA)), null);

    @Test
    void narrowerOf_aNamedStep_isItsChildClades() {
        assertThat(trail.narrowerOf(INSECTA)).containsExactly(HOLOMETABOLA);
    }

    @Test
    void narrowerOf_anEolNode_isNone() {
        CladeStep eolNode = CladeStep.of(CladeStep.Kind.EOL_NODE, null, "Blattoidea", null, null, Optional.empty(),
                CladeRegion.ANIMAL, null, List.of());

        assertThat(trail.narrowerOf(eolNode)).isEmpty();
        assertThat(nte.counts().violations("CladeTrail.narrowerOf.step")).isEmpty();
    }

    @Test
    void narrowerOf_aMalformedStep_isNone_andIsCounted() {
        CladeStep malformed = CladeStep.of(CladeStep.Kind.BOOKMARK, null, "Insecta", null, null, Optional.empty(),
                CladeRegion.ANIMAL, null, List.of());

        assertThat(trail.narrowerOf(malformed)).isEmpty();
        assertThat(nte.counts().violationsUnder("CladeTrail.narrowerOf.step")).isNotEmpty();
    }
}
