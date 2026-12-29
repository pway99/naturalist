package com.naturalist.console.ecology;

import com.naturalist.vertebrates.VertebratesDomain;
import com.naturalist.arachnids.ArachnidsDomain;
import com.naturalist.ecology.journal.ParticipantRefCodec;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.library.EntityRefResolver;
import com.naturalist.plants.PlantsDomain;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Set;

/**
 * Wires the log's participant codec. The classpath is the switch, as it is for every other mock: the api-only
 * double lives in {@code ecology-repository-test}, which only tests carry, so the production codec is registered
 * exactly when that jar is absent. A bean-level condition would depend on registration order, and two codecs
 * would fail every console context at startup.
 *
 * <p><b>The trap.</b> The switch is the classpath, not the profile: with the {@code ecology-repository-test} jar
 * on the classpath, outside the {@code mock-data} profile too, no production codec loads, and the log's pages
 * run on the mock codec, which knows only insects, plants, arachnids and vertebrates. A test or tool that adds that jar to a real
 * deployment's classpath changes what the app can store and read.
 */
@Configuration
class EcologyConfiguration {

    @Bean
    @ConditionalOnMissingClass("com.naturalist.ecology.journal.EcologyParticipantRefCodecMock")
    ParticipantRefCodec participantRefCodec(EntityRefResolver resolver) {
        return new EcologyParticipantRefCodec(resolver,
                Set.of(new InsectsDomain().value(), new PlantsDomain().value(),
                        new ArachnidsDomain().value(), new VertebratesDomain().value()));
    }
}
