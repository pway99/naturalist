package com.naturalist.plants;

import com.naturalist.ddd.EntityName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PlantRankNameTest {

    @Test
    void readBuildsThePermitForAStoredRank() {
        assertThat(PlantRankName.read("GENUS", "quercus")).isEqualTo(PlantGenusName.of("quercus"));
    }

    @Test
    void readKeepsAMalformedSlugForTheConsumer() {
        PlantRankName read = PlantRankName.read("SPECIES", "Not Kebab");
        assertThat(read).isInstanceOf(PlantSpeciesName.class);
        assertThat(((EntityName) read).isValid()).isFalse();
    }

    @Test
    void readAnswersNullForABlankUnknownOrNonPlantRank() {
        assertThat(PlantRankName.read(null, "x")).isNull();
        assertThat(PlantRankName.read("", "x")).isNull();
        assertThat(PlantRankName.read("TRIBE", "x")).isNull();
        assertThat(PlantRankName.read("SUBSPECIES", "x")).isNull();
    }
}
