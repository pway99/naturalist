package com.naturalist.console;

import com.naturalist.identification.IdentificationCommand;
import com.naturalist.identification.IdentificationReceiver;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The shared identification pipeline is wired into the console: the one {@link IdentificationCommand} is the core's
 * {@code IdentificationCommandImpl}, and Spring hands it every {@link IdentificationReceiver} on the classpath -- the
 * insects receiver today, anchored at Insecta.
 */
@SpringBootTest
class IdentificationWiringTest {

    @Autowired
    IdentificationCommand command;

    @Test
    void theCommandIsTheSharedPipeline_holdingTheInsectsReceiver() {
        Object pipeline = AopTestUtils.getUltimateTargetObject(command);
        assertThat(pipeline.getClass().getSimpleName()).isEqualTo("IdentificationCommandImpl");

        @SuppressWarnings("unchecked")
        List<IdentificationReceiver<?>> receivers =
                (List<IdentificationReceiver<?>>) ReflectionTestUtils.getField(pipeline, "receivers");

        assertThat(receivers)
                .as("every receiver on the classpath reaches the pipeline")
                .extracting(IdentificationReceiver::anchor, IdentificationReceiver::space)
                .contains(tuple("Insecta", "insects"));
    }
}
