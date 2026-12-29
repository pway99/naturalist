package com.naturalist.console;

import com.naturalist.identification.IdentificationCommand;
import com.naturalist.identification.IdentificationReceiver;
import com.naturalist.identification.RankPhotoKeeper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.util.AopTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The shared identification pipeline is wired into the console: the one {@link IdentificationCommand} is the core's
 * {@code IdentificationCommandImpl}, and Spring hands it every {@link IdentificationReceiver} on the classpath -- the
 * insects receiver, anchored at Insecta, the arachnids receiver, anchored at Arachnida, the plants receiver, anchored at
 * Archaeplastida, and the vertebrates receiver, anchored at Reptilia. Moving a rank photo takes the same receivers and, for every domain one of them writes into, the
 * {@link RankPhotoKeeper} that holds its photos.
 */
@SpringBootTest
class IdentificationWiringTest {

    @Autowired
    IdentificationCommand command;

    @Autowired
    List<IdentificationReceiver<?>> receivers;

    @Autowired
    List<RankPhotoKeeper<?>> keepers;

    @Test
    void theCommandIsTheSharedPipeline_holdingEveryDomainsReceiver() {
        Object pipeline = AopTestUtils.getUltimateTargetObject(command);
        assertThat(pipeline.getClass().getSimpleName()).isEqualTo("IdentificationCommandImpl");

        assertThat(receivers)
                .as("the context holds every receiver on the classpath, which Spring hands the pipeline")
                .extracting(IdentificationReceiver::anchor)
                .contains("Insecta", "Arachnida", "Archaeplastida", "Reptilia");
    }

    /** A receiver without a keeper would refuse every move to an EOL page of its domain. */
    @Test
    void everyReceiverHasAKeeper() {
        assertThat(keepers)
                .extracting(keeper -> keeper.domain().value())
                .containsExactlyInAnyOrderElementsOf(receivers.stream()
                        .map(receiver -> receiver.domain().value())
                        .toList());
    }
}
