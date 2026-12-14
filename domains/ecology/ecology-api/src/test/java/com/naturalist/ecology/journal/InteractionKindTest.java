package com.naturalist.ecology.journal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InteractionKindTest {

    @Test
    void everyKind_hasANonBlankLabel() {
        for (InteractionKind kind : InteractionKind.values()) {
            assertThat(kind.label()).as(kind.name()).isNotBlank();
        }
    }

    @Test
    void everyOntologyTerm_whenPresent_isAnAbsoluteUri() {
        for (InteractionKind kind : InteractionKind.values()) {
            kind.ontologyTerm().ifPresent(term -> assertThat(term).as(kind.name()).startsWith("http"));
        }
    }
}
