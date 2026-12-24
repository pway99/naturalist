package com.naturalist.taxonomy;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class LinealRankTest {

    @Test
    void label_isTheRankAsAPageShowsIt() {
        assertThat(Arrays.stream(LinealRank.values()).map(LinealRank::label)).containsExactly(
                "Kingdom", "Phylum", "Class", "Order", "Family", "Genus", "Species", "Subspecies");
    }
}
