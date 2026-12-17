package com.naturalist.ecology.console;

import com.naturalist.ecology.journal.ConditionQuery;
import com.naturalist.ecology.journal.Conditions;
import com.naturalist.ecology.journal.JournalConditions;
import com.naturalist.ecology.journal.Pattern;
import com.naturalist.ecology.journal.PatternQuery;
import com.naturalist.ecology.journal.PatternSubject;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.journal.Stakeout;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import com.naturalist.data.NaturalistTestExtension;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.ui.ConcurrentModel;

import static org.assertj.core.api.Assertions.assertThat;

/** A read page never throws: when the pattern lookup fails, the page shows with nothing counted. */
class JournalControllerDegradeTest {

    @Test
    void patterns_whenTheLookupFails_rendersThePageWithWhatItHas() {
        PatternQuery failing = new PatternQuery() {
            @Override
            public Pattern forNaturalist(NaturalistName naturalist, PatternSubject subject) {
                throw new IllegalStateException("the lookup is down");
            }
        };
        JournalController controller = new JournalController(JournalControllerTestConfig.ECOLOGY.journalQuery(),
                JournalControllerTestConfig.ECOLOGY.journalCommand(), JournalControllerTestConfig.ECOLOGY.conditionQuery(),
                failing, JournalControllerTestConfig.ECOLOGY.participantQuery(), JournalControllerTestConfig.IMAGE_STORE,
                JournalControllerTestConfig.ECOLOGY.participantRefCodec(), JournalControllerTestConfig.ECOLOGY.zoneQuery(),
                JournalControllerTestConfig.ECOLOGY.identificationCommand());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("naturalist.currentNaturalistName", "patrick-way");
        MockHttpServletResponse response = new MockHttpServletResponse();
        ConcurrentModel model = new ConcurrentModel();

        String view = controller.patterns("insects|SPECIES|apis-mellifera", null, null, request, response, model);

        assertThat(view).isEqualTo("ecology/pattern");
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(model.getAttribute("pattern")).isInstanceOfSatisfying(JournalViews.PatternPage.class,
                page -> assertThat(page.entries()).isZero());
    }

    @RegisterExtension
    static final NaturalistTestExtension database = JournalControllerTestConfig.DATABASE;

    @Test
    void sighting_withAnInvalidSoilReading_rendersTheConditionsBoxWithoutIt() {
        ConditionQuery invalidReading = new ConditionQuery() {
            @Override
            public JournalConditions forEntries(Collection<Sighting> sightings, Collection<Stakeout> stakeouts) {
                Map<SightingId, Conditions> bySighting = new HashMap<>();
                sightings.forEach(sighting -> bySighting.put(sighting.id(),
                        new Conditions(null, new Conditions.SoilReading(null, null, null, null))));
                return new JournalConditions(bySighting, Map.of());
            }
        };
        JournalController controller = new JournalController(JournalControllerTestConfig.ECOLOGY.journalQuery(),
                JournalControllerTestConfig.ECOLOGY.journalCommand(), invalidReading,
                JournalControllerTestConfig.ECOLOGY.patternQuery(), JournalControllerTestConfig.ECOLOGY.participantQuery(),
                JournalControllerTestConfig.IMAGE_STORE, JournalControllerTestConfig.ECOLOGY.participantRefCodec(),
                JournalControllerTestConfig.ECOLOGY.zoneQuery(),
                JournalControllerTestConfig.ECOLOGY.identificationCommand());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("naturalist.currentNaturalistName", "patrick-way");
        MockHttpServletResponse response = new MockHttpServletResponse();
        ConcurrentModel model = new ConcurrentModel();

        String view = controller.sighting(TestEcologyIdentifiers.Sightings.BeeOnBorage.id, null, null, null, null, null,
                null, request, response, model);

        assertThat(view).isEqualTo("ecology/sighting");
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(model.getAttribute("sighting")).isInstanceOfSatisfying(JournalViews.SightingPage.class,
                page -> assertThat(page.conditions().soilTemperature()).isNull());
    }
}
