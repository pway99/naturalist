package com.naturalist.library;

import com.naturalist.clades.Arachnida;
import com.naturalist.taxonomy.LinealRank;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class CladeRanksTest {

    @Test
    void arachnidaIsAClass() {
        assertThat(CladeRanks.rankFor(new Arachnida())).isEqualTo(Optional.of(LinealRank.CLASS));
    }
}
