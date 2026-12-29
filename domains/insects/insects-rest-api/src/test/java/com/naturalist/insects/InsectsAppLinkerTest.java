package com.naturalist.insects;

import com.naturalist.catalog.EntityRef;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;

class InsectsAppLinkerTest {

    private static final InsectsDomain INSECTS = new InsectsDomain();

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private final InsectsAppLinker linker = new InsectsAppLinker();

    @Test
    void aSpeciesHasACard_andAnotherRankHasNone() {
        assertThat(linker.appLinkFor(new EntityRef(INSECTS, InsectSpeciesName.of("battus-philenor"))))
                .isEqualTo("/app/insects/battus-philenor");
        assertThat(linker.appLinkFor(new EntityRef(INSECTS, InsectGenusName.of("battus")))).isNull();
        assertThat(counts.violations()).isEmpty();
    }

    @Test
    void aMissingOrInvalidRef_hasNoLink_andIsCounted() {
        assertThat(linker.appLinkFor(null)).isNull();
        assertThat(linker.appLinkFor(new EntityRef(INSECTS, InsectSpeciesName.of("Not Kebab")))).isNull();
        assertThat(counts.violationsUnder("InsectsAppLinker.appLinkFor.ref")).hasSize(2);
    }
}
