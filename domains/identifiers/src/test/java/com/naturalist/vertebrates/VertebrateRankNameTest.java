package com.naturalist.vertebrates;

import com.naturalist.taxonomy.LinealRank;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class VertebrateRankNameTest {

    @Test
    void aFamilyNameNeverEqualsAGenusNameWithTheSameSlug() {
        assertThat(VertebrateFamilyName.of("corvidae")).isNotEqualTo(VertebrateGenusName.of("corvidae"));
    }

    @Test
    void readBuildsThePermitForAStoredRank() {
        assertThat(VertebrateRankName.read("GENUS", "crotalus")).isEqualTo(VertebrateGenusName.of("crotalus"));
    }

    @Test
    void readAnswersNullForABlankUnknownOrNonVertebrateRank() {
        assertThat(VertebrateRankName.read(null, "x")).isNull();
        assertThat(VertebrateRankName.read("", "x")).isNull();
        assertThat(VertebrateRankName.read("TRIBE", "x")).isNull();
        assertThat(VertebrateRankName.read("CLASS", "x")).isNull();
    }

    @Test
    void ofBuildsEachPermitWithItsRank() {
        for (LinealRank rank : new LinealRank[]{LinealRank.ORDER, LinealRank.FAMILY, LinealRank.GENUS, LinealRank.SPECIES}) {
            assertThat(VertebrateRankName.of("squamata", rank).rank()).isEqualTo(rank);
        }
    }
}
