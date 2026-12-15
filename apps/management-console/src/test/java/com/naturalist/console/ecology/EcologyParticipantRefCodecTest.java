package com.naturalist.console.ecology;

import com.naturalist.arachnids.ArachnidSpeciesName;
import com.naturalist.arachnids.ArachnidsDomain;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ecology.journal.ParticipantRefCodec;
import com.naturalist.library.EntityRefResolver;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class EcologyParticipantRefCodecTest {

    private final EntityRefResolver resolver = new EntityRefResolver() {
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
    };

    private final EcologyParticipantRefCodec codec = new EcologyParticipantRefCodec(resolver, Set.of("insects"));

    @Test
    void supports_nullRef_answersFalse() {
        assertThat(codec.supports(null)).isFalse();
    }

    @Test
    void codec_arachnidRef_supported() {
        ParticipantRefCodec production = new EcologyConfiguration().participantRefCodec(resolver);
        EntityRef spider = new EntityRef(new ArachnidsDomain(), ArachnidSpeciesName.of("misumena-vatia"));

        assertThat(production.supports(spider)).isTrue();
    }
}
