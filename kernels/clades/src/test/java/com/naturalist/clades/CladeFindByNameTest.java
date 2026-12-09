package com.naturalist.clades;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** {@link Clade#find(CladeName)} reads a clade by its typed name. */
class CladeFindByNameTest {

    @Test
    void findByName_resolvesAKnownSlug() {
        assertThat(Clade.find(CladeName.of("holometabola"))).contains(new Holometabola());
    }

    @Test
    void findByName_isEmptyForAnUnknownMalformedOrMissingName() {
        assertThat(Clade.find(CladeName.of("not-a-real-clade"))).isEmpty();
        assertThat(Clade.find(CladeName.of("Holometabola"))).isEmpty();
        assertThat(Clade.find(CladeName.of(null))).isEmpty();
        assertThat(Clade.find((CladeName) null)).isEmpty();
    }
}
