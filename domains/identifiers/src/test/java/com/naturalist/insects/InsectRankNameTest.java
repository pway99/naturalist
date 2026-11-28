package com.naturalist.insects;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.taxonomy.LinealRank;
import com.naturalist.ddd.EntityName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InsectRankNameTest {

    @Test
    void species() {
        InsectRankName result = InsectRankName.of("battus-philenor", LinealRank.SPECIES);
        assertThat(result).isInstanceOf(InsectSpeciesName.class);
        assertThat(result.value()).isEqualTo("battus-philenor");
    }

    @Test
    void genus() {
        InsectRankName result = InsectRankName.of("battus", LinealRank.GENUS);
        assertThat(result).isInstanceOf(InsectGenusName.class);
        assertThat(result.value()).isEqualTo("battus");
    }

    @Test
    void family() {
        InsectRankName result = InsectRankName.of("papilionidae", LinealRank.FAMILY);
        assertThat(result).isInstanceOf(InsectFamilyName.class);
        assertThat(result.value()).isEqualTo("papilionidae");
    }

    @Test
    void order() {
        InsectRankName result = InsectRankName.of("lepidoptera", LinealRank.ORDER);
        assertThat(result).isInstanceOf(InsectOrderName.class);
        assertThat(result.value()).isEqualTo("lepidoptera");
    }

    @Test
    void subspecies() {
        InsectRankName result = InsectRankName.of("battus-philenor-hirsuta", LinealRank.SUBSPECIES);
        assertThat(result).isInstanceOf(InsectSubspeciesName.class);
        assertThat(result.value()).isEqualTo("battus-philenor-hirsuta");
    }

    @ParameterizedTest
    @EnumSource(value = LinealRank.class, names = {"KINGDOM", "PHYLUM", "CLASS"})
    void rejectsNonInsectRanks(LinealRank rank) {
        assertThatThrownBy(() -> InsectRankName.of("test", rank))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("[InsectRankName.of.insectRank]");
    }

    @Test
    void rejectsNullRank() {
        assertThatThrownBy(() -> InsectRankName.of("battus", null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("[InsectRankName.of.rank]");
    }

    @Test
    void rejectsSlugThatIsNotKebabCase() {
        assertThatThrownBy(() -> InsectRankName.of("Battus Philenor", LinealRank.SPECIES))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("[InsectRankName.of.slug]");
    }

    @Test
    void readBuildsThePermitForAStoredRank() {
        assertThat(InsectRankName.read("FAMILY", "papilionidae")).isEqualTo(InsectFamilyName.of("papilionidae"));
    }

    @Test
    void readKeepsAMalformedSlugForTheConsumer() {
        InsectRankName read = InsectRankName.read("SPECIES", "Not Kebab");
        assertThat(read).isInstanceOf(InsectSpeciesName.class);
        assertThat(((EntityName) read).isValid()).isFalse();
    }

    @Test
    void readAnswersNullForABlankUnknownOrHigherRank() {
        assertThat(InsectRankName.read(null, "x")).isNull();
        assertThat(InsectRankName.read("", "x")).isNull();
        assertThat(InsectRankName.read("TRIBE", "x")).isNull();
        assertThat(InsectRankName.read("CLASS", "insecta")).isNull();
    }
}
