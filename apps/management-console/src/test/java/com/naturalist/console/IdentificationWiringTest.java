package com.naturalist.console;

import com.naturalist.identification.IdentificationCommand;
import com.naturalist.identification.IdentificationReceiver;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.util.AopTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The shared identification pipeline is wired into the console: the one {@link IdentificationCommand} is the core's
 * {@code IdentificationCommandImpl}, and Spring hands it every {@link IdentificationReceiver} on the classpath -- the
 * insects receiver, anchored at Insecta, the arachnids receiver, anchored at Arachnida, and the plants receiver, anchored
 * at Archaeplastida.
 */
@SpringBootTest
class IdentificationWiringTest {

    @Autowired
    IdentificationCommand command;

    @Autowired
    List<IdentificationReceiver<?>> receivers;

    @Test
    void theCommandIsTheSharedPipeline_holdingTheInsectsArachnidsAndPlantsReceivers() {
        Object pipeline = AopTestUtils.getUltimateTargetObject(command);
        assertThat(pipeline.getClass().getSimpleName()).isEqualTo("IdentificationCommandImpl");

        assertThat(receivers)
                .as("the context holds every receiver on the classpath, which Spring hands the pipeline")
                .extracting(IdentificationReceiver::anchor, IdentificationReceiver::space)
                .contains(tuple("Insecta", "insects"), tuple("Arachnida", "arachnids"),
                        tuple("Archaeplastida", "plants"));
    }
}
