package com.naturalist.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.ddd.NamedValues;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CacheNameTest {

    @Test
    void of_keepsAKebabValue() {
        assertThat(NamedValues.value(CacheName.of("tree-of-life"))).isEqualTo("tree-of-life");
        assertThat(CacheName.of("tree-of-life")).hasToString("tree-of-life");
    }

    @Test
    void of_keepsWhatIsNotKebabCase_asInvalid() {
        assertThat(CacheName.of("tree-of-life").isValid()).isTrue();
        assertThat(CacheName.of("Tree_Of_Life").isValid()).isFalse();
        assertThat(CacheName.of("").isValid()).isFalse();
        assertThat(CacheName.of(null).isValid()).isFalse();
    }

    @Test
    void jackson_writesTheBareValue() throws Exception {
        assertThat(new ObjectMapper().writeValueAsString(CacheName.of("a-b"))).isEqualTo("\"a-b\"");
    }
}
