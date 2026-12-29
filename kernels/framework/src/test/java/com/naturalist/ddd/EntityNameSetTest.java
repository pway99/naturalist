package com.naturalist.ddd;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EntityNameSetTest {

    private static final class ToolName extends EntityName {
        ToolName(String value) {
            super(value);
        }

        @Override
        public int maxLength() {
            return 20;
        }
    }

    @Test
    void containsItsNames_andNoNull() {
        EntityNameSet<ToolName> names = EntityNameSet.of(List.of(new ToolName("spade")));

        assertThat(names.contains(new ToolName("spade"))).isTrue();
        assertThat(names.contains(new ToolName("rake"))).isFalse();
        assertThat(names.contains(null)).isFalse();
    }
}
