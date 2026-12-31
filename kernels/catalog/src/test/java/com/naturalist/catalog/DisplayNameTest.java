package com.naturalist.catalog;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.taxonomy.ScientificName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class DisplayNameTest {

    private static final ScientificName BATTUS_PHILENOR = ScientificName.of("Battus philenor");

    @Test
    void anOrganismIsShownByItsCommonName() {
        assertThat(DisplayName.ofOrganism(Set.of(CommonName.of("pipevine swallowtail")), BATTUS_PHILENOR))
                .isEqualTo(DisplayName.of("pipevine swallowtail"));
    }

    @Test
    void anOrganismWithoutACommonNameIsShownByItsScientificName() {
        assertThat(DisplayName.ofOrganism(Set.of(), BATTUS_PHILENOR)).isEqualTo(DisplayName.of("Battus philenor"));
    }

    @Test
    void aBrokenCommonNameIsLeftOut() {
        assertThat(DisplayName.ofOrganism(Set.of(CommonName.of(" ")), BATTUS_PHILENOR))
                .isEqualTo(DisplayName.of("Battus philenor"));
        assertThat(DisplayName.ofOrganism(null, BATTUS_PHILENOR)).isEqualTo(DisplayName.of("Battus philenor"));
    }

    @Test
    void aSlugIsReadAsWords() {
        assertThat(DisplayName.ofSlug("honey-bee")).isEqualTo(DisplayName.of("Honey bee"));
    }

    @Test
    void onlyANameThatSaysSomethingIsValid() {
        assertThat(DisplayName.of("Honey bee").isValid()).isTrue();
        assertThat(DisplayName.of("").isNotValid()).isTrue();
        assertThat(DisplayName.of(null).isNotValid()).isTrue();
    }

    @Test
    void jsonIsThePlainName() throws Exception {
        ObjectMapper json = new ObjectMapper();
        assertThat(json.writeValueAsString(DisplayName.of("Honey bee"))).isEqualTo("\"Honey bee\"");
        assertThat(json.readValue("\"Honey bee\"", DisplayName.class)).isEqualTo(DisplayName.of("Honey bee"));
    }
}
