package com.naturalist.ecology.console;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ecology.log.ParticipantRefCodec;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The participant picker offers only what the log can store: a catalogue hit whose domain the codec does not
 * support is left out, quietly. Driven directly, with a codec that supports insects only.
 */
class LogControllerPickerTest {

    @Test
    void picker_dropsHitsFromADomainTheCodecDoesNotSupport() {
        ParticipantRefCodec insectsOnly = new ParticipantRefCodec() {
            @Override
            public boolean supports(EntityRef ref) {
                return ref.domain().value().equals("insects");
            }

            @Override
            public String rankOf(EntityRef ref) {
                return LogControllerTestConfig.ECOLOGY.participantRefCodec().rankOf(ref);
            }

            @Override
            public @Nullable EntityRef resolve(String domain, String rank, String name) {
                return LogControllerTestConfig.ECOLOGY.participantRefCodec().resolve(domain, rank, name);
            }
        };
        LogController controller = new LogController(LogControllerTestConfig.ECOLOGY.logQuery(),
                LogControllerTestConfig.ECOLOGY.logCommand(), LogControllerTestConfig.ECOLOGY.conditionQuery(),
                LogControllerTestConfig.ECOLOGY.patternQuery(),
                LogControllerTestConfig.ECOLOGY.participantQuery(insectsOnly),
                LogControllerTestConfig.IMAGE_STORE, insectsOnly, LogControllerTestConfig.ECOLOGY.zoneQuery());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("naturalist.currentNaturalistName", "patrick-way");

        ResponseEntity<List<LogViews.ParticipantChoice>> bees = controller.participants("apis-mellifera", request);
        ResponseEntity<List<LogViews.ParticipantChoice>> borage = controller.participants("borago-officinalis",
                request);

        assertThat(bees.getBody()).extracting(LogViews.ParticipantChoice::domain).containsExactly("insects");
        assertThat(borage.getBody()).isEmpty();
    }
}
