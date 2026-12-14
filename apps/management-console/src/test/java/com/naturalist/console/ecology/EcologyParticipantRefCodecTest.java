package com.naturalist.console.ecology;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.library.EntityRefResolver;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class EcologyParticipantRefCodecTest {

    private final EcologyParticipantRefCodec codec = new EcologyParticipantRefCodec(new EntityRefResolver() {
        @Override
        public DomainId domain() {
            throw new UnsupportedOperationException("not used");
        }

        @Override
        public String rankOf(EntityRef subject) {
            throw new UnsupportedOperationException("not used");
        }

        @Override
        public @Nullable EntityRef resolve(String domain, String rank, String name) {
            return null;
        }
    }, Set.of("insects"));

    @Test
    void supports_nullRef_answersFalse() {
        assertThat(codec.supports(null)).isFalse();
    }
}
