package com.naturalist.authority.eol.hierarchy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class EolSearchNameTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Quercus agrifolia var. oxyadenia|quercus agrifolia oxyadenia",
            "Quercus agrifolia oxyadenia|quercus agrifolia oxyadenia",
            "Apis (Apis) mellifera|apis mellifera",
            "Bursaria bütschlii|bursaria butschlii",
            "× Pleuriditrichum|pleuriditrichum",
            "x Pleuriditrichum|pleuriditrichum",
            "Rosa 'Peace'|rosa peace",
            "  Danaus   plexippus  |danaus plexippus",
            "Carex sect. Phacocystis|carex phacocystis",
            "Poa annua subsp. annua|poa annua annua",
            "Galium f. album|galium album",
            "Xanthium strumarium|xanthium strumarium",
            "Carex x|carex x",
            "Rosa x hybrida|rosa hybrida"
    })
    void matchKeyNormalisesTheName(String input, String expected) {
        assertThat(EolSearchName.of(input).matchKey()).isEqualTo(expected);
    }

    @Test
    void matchKey_trimsLeadingAndTrailingWhitespace() {
        assertThat(EolSearchName.of("  Danaus   plexippus  ").matchKey()).isEqualTo("danaus plexippus");
    }

    @Test
    void matchKeyNeverLowercasesWithDefaultLocale() {
        Locale original = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr"));
        try {
            assertThat(EolSearchName.of("ILIUM").matchKey()).isEqualTo("ilium");
        } finally {
            Locale.setDefault(original);
        }
    }
}
