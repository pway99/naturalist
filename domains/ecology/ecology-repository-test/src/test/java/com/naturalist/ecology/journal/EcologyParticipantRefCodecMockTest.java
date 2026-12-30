package com.naturalist.ecology.journal;

import com.naturalist.vertebrates.VertebratesDomain;
import com.naturalist.vertebrates.VertebrateSpeciesName;
import com.naturalist.arachnids.ArachnidSpeciesName;
import com.naturalist.arachnids.ArachnidsDomain;
import com.naturalist.catalog.EntityRef;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EcologyParticipantRefCodecMockTest {

    @Test
    void supports_nullRef_answersFalse() {
        assertThat(new EcologyParticipantRefCodecMock().supports(null)).isFalse();
    }

    @Test
    void codec_arachnidRef_supported() {
        EcologyParticipantRefCodecMock codec = new EcologyParticipantRefCodecMock();
        EntityRef spider = new EntityRef(new ArachnidsDomain(), ArachnidSpeciesName.of("misumena-vatia"));

        assertThat(codec.supports(spider)).isTrue();
        assertThat(codec.rankOf(spider)).isEqualTo("SPECIES");
        assertThat(codec.resolve("arachnids", "SPECIES", "misumena-vatia")).isEqualTo(spider);
    }

    @Test
    void codec_vertebrateRef_supported() {
        EcologyParticipantRefCodecMock codec = new EcologyParticipantRefCodecMock();
        EntityRef lizard = new EntityRef(new VertebratesDomain(), VertebrateSpeciesName.of("sceloporus-occidentalis"));

        assertThat(codec.supports(lizard)).isTrue();
        assertThat(codec.rankOf(lizard)).isEqualTo("SPECIES");
        assertThat(codec.resolve("vertebrates", "SPECIES", "sceloporus-occidentalis")).isEqualTo(lizard);
        assertThat(codec.resolve("vertebrates", "KINGDOM", "sceloporus-occidentalis")).isNull();
    }
}
