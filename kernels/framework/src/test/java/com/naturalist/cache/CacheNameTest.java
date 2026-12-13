package com.naturalist.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CacheNameTest {

    @Test
    void of_keepsAKebabValue() {
        assertThat(CacheName.of("tree-of-life").value()).isEqualTo("tree-of-life");
        assertThat(CacheName.of("tree-of-life")).hasToString("tree-of-life");
    }

    @Test
    void of_refusesWhatIsNotKebabCase() {
        assertThatThrownBy(() -> CacheName.of("Tree_Of_Life")).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> CacheName.of("")).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> CacheName.of(null)).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void jackson_writesTheBareValue() throws Exception {
        assertThat(new ObjectMapper().writeValueAsString(CacheName.of("a-b"))).isEqualTo("\"a-b\"");
    }
}
