package com.naturalist.arachnids;

import com.naturalist.taxonomy.LinealRank;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ArachnidRankNameTest {

    @Test
    void aFamilyNameNeverEqualsAGenusNameWithTheSameSlug() {
        assertThat(ArachnidFamilyName.of("thomisidae")).isNotEqualTo(ArachnidGenusName.of("thomisidae"));
    }

    @Test
    void readBuildsThePermitForAStoredRank() {
        assertThat(ArachnidRankName.read("GENUS", "latrodectus")).isEqualTo(ArachnidGenusName.of("latrodectus"));
    }

    @Test
    void readAnswersNullForABlankUnknownOrNonArachnidRank() {
        assertThat(ArachnidRankName.read(null, "x")).isNull();
        assertThat(ArachnidRankName.read("", "x")).isNull();
        assertThat(ArachnidRankName.read("TRIBE", "x")).isNull();
        assertThat(ArachnidRankName.read("CLASS", "x")).isNull();
    }

    @Test
    void ofBuildsEachPermitWithItsRank() {
        for (LinealRank rank : new LinealRank[]{LinealRank.ORDER, LinealRank.FAMILY, LinealRank.GENUS, LinealRank.SPECIES}) {
            assertThat(ArachnidRankName.of("araneae", rank).rank()).isEqualTo(rank);
        }
    }
}
