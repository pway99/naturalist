package com.naturalist.fieldnotes;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.ddd.NamedValues;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CommonNameTest {

    @Test
    void onlyANameThatSaysSomethingAndFitsTheStoreIsValid() {
        assertThat(CommonName.of("pipevine swallowtail").isValid()).isTrue();
        assertThat(CommonName.of("a".repeat(128)).isValid()).isTrue();
        assertThat(CommonName.of("a".repeat(129)).isNotValid()).isTrue();
        assertThat(CommonName.of("   ").isNotValid()).isTrue();
        assertThat(CommonName.of("").isNotValid()).isTrue();
        assertThat(CommonName.of(null).isNotValid()).isTrue();
    }

    @Test
    void theNameIsKeptAsWritten() {
        assertThat(NamedValues.value(CommonName.of("  pipevine swallowtail  "))).isEqualTo("  pipevine swallowtail  ");
    }

    @Test
    void jsonIsThePlainName() throws Exception {
        ObjectMapper json = new ObjectMapper();
        CommonName pipe = CommonName.of("California Dutchman's pipe");

        assertThat(json.writeValueAsString(pipe)).isEqualTo("\"California Dutchman's pipe\"");
        assertThat(json.readValue("\"California Dutchman's pipe\"", CommonName.class)).isEqualTo(pipe);
    }

    @Test
    void first_isAlphabeticalWhateverTheOrderOfTheSet() {
        Set<CommonName> names = new LinkedHashSet<>(List.of(CommonName.of("Pipevine"), CommonName.of("california pipevine")));

        assertThat(CommonName.first(names)).contains(CommonName.of("california pipevine"));
    }

    @Test
    void first_withoutAName_isEmpty() {
        assertThat(CommonName.first(Set.of())).isEmpty();
        assertThat(CommonName.first(null)).isEmpty();
    }

    @Test
    void first_leavesOutABrokenName() {
        Set<CommonName> names = new LinkedHashSet<>(Arrays.asList(CommonName.of(" "), null, CommonName.of("Pipevine")));

        assertThat(CommonName.first(names)).contains(CommonName.of("Pipevine"));
    }
}
