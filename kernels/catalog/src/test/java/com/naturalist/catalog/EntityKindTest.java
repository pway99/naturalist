package com.naturalist.catalog;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EntityKindTest {

    @Test
    void jsonIsTheSlug() throws Exception {
        assertThat(new ObjectMapper().writeValueAsString(EntityKind.values()))
                .isEqualTo("[\"insect\",\"arachnid\",\"vertebrate\",\"plant\",\"compound\",\"product\",\"garden-program\"]");
    }
}
