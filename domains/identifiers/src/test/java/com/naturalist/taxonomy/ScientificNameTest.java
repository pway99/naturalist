package com.naturalist.taxonomy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScientificNameTest {

    @Test
    void aSpeciesIsNamedByItsGenusAndItsEpithet() {
        assertThat(ScientificName.ofSpecies(TaxonomicGenus.of("Battus"), TaxonomicSpecies.of("philenor")))
                .isEqualTo(ScientificName.of("Battus philenor"));
    }

    @Test
    void aSpeciesWithoutAGenusHasNoName() {
        assertThatThrownBy(() -> ScientificName.ofSpecies(null, TaxonomicSpecies.of("philenor")))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void onlyANameThatSaysSomethingIsValid() {
        assertThat(ScientificName.of("Papilionidae").isValid()).isTrue();
        assertThat(ScientificName.of(" ").isNotValid()).isTrue();
        assertThat(ScientificName.of(null).isNotValid()).isTrue();
    }

    @Test
    void jsonIsThePlainName() throws Exception {
        ObjectMapper json = new ObjectMapper();
        assertThat(json.writeValueAsString(ScientificName.of("Battus philenor"))).isEqualTo("\"Battus philenor\"");
        assertThat(json.readValue("\"Battus philenor\"", ScientificName.class)).isEqualTo(ScientificName.of("Battus philenor"));
    }
}
