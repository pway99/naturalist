package com.naturalist.console.ecology;

import com.naturalist.vertebrates.VertebratesDomain;
import com.naturalist.vertebrates.VertebrateSpeciesName;
import com.naturalist.arachnids.ArachnidSpeciesName;
import com.naturalist.arachnids.ArachnidsDomain;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ecology.journal.ParticipantRefCodec;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.library.EntityRefResolver;
import com.naturalist.test.observability.ObserverCounts;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;

class EcologyParticipantRefCodecTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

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

    @Test
    void codec_vertebrateRef_supported() {
        ParticipantRefCodec production = new EcologyConfiguration().participantRefCodec(resolver);
        EntityRef lizard = new EntityRef(new VertebratesDomain(), VertebrateSpeciesName.of("sceloporus-occidentalis"));

        assertThat(production.supports(lizard)).isTrue();
    }

    @Test
    void rankOf_nullRef_isRefusedBeforeTheResolver() {
        assertThatThrownBy(() -> codec.rankOf(null)).isInstanceOf(InvariantViolationException.class);

        assertThat(counts.violations("EcologyParticipantRefCodec.rankOf.ref")).hasSize(1);
    }

    @Test
    void resolve_aStoredReferenceWithAMissingPart_isCountedAndNamesNothing() {
        assertThat(codec.resolve("insects", " ", "battus-philenor")).isNull();

        assertThat(counts.violations("EcologyParticipantRefCodec.resolve.rank")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("warn"));
    }
}
