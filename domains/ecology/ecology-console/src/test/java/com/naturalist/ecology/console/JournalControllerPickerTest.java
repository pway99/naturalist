package com.naturalist.ecology.console;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ecology.journal.ParticipantRefCodec;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The participant picker offers only what the journal can store: a catalogue hit whose domain the codec does not
 * support is left out, quietly. Driven directly, with a codec that supports insects only.
 */
class JournalControllerPickerTest {

    @Test
    void picker_dropsHitsFromADomainTheCodecDoesNotSupport() {
        ParticipantRefCodec insectsOnly = new ParticipantRefCodec() {
            @Override
            public boolean supports(EntityRef ref) {
                return ref.domain().value().equals("insects");
            }

            @Override
            public String rankOf(EntityRef ref) {
                return JournalControllerTestConfig.ECOLOGY.participantRefCodec().rankOf(ref);
            }

            @Override
            public @Nullable EntityRef resolve(String domain, String rank, String name) {
                return JournalControllerTestConfig.ECOLOGY.participantRefCodec().resolve(domain, rank, name);
            }
        };
        JournalController controller = new JournalController(JournalControllerTestConfig.ECOLOGY.journalQuery(),
                JournalControllerTestConfig.ECOLOGY.journalCommand(), JournalControllerTestConfig.ECOLOGY.conditionQuery(),
                JournalControllerTestConfig.ECOLOGY.patternQuery(),
                JournalControllerTestConfig.ECOLOGY.participantQuery(insectsOnly),
                JournalControllerTestConfig.IMAGE_STORE, insectsOnly, JournalControllerTestConfig.ECOLOGY.zoneQuery(),
                JournalControllerTestConfig.ECOLOGY.identificationCommand());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("naturalist.currentNaturalistName", "patrick-way");

        ResponseEntity<List<JournalViews.ParticipantChoice>> bees = controller.participants("apis-mellifera", request);
        ResponseEntity<List<JournalViews.ParticipantChoice>> borage = controller.participants("borago-officinalis",
                request);

        assertThat(bees.getBody()).extracting(JournalViews.ParticipantChoice::domain).containsExactly("insects");
        assertThat(borage.getBody()).isEmpty();
    }
}
