package com.naturalist.ecology.console;

import com.naturalist.ecology.log.ConditionQuery;
import com.naturalist.ecology.log.Conditions;
import com.naturalist.ecology.log.LogConditions;
import com.naturalist.ecology.log.Pattern;
import com.naturalist.ecology.log.PatternQuery;
import com.naturalist.ecology.log.PatternSubject;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.ecology.log.Sighting;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.log.Stakeout;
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
class LogControllerDegradeTest {

    @Test
    void patterns_whenTheLookupFails_rendersThePageWithWhatItHas() {
        PatternQuery failing = new PatternQuery() {
            @Override
            public Pattern forNaturalist(NaturalistName naturalist, PatternSubject subject) {
                throw new IllegalStateException("the lookup is down");
            }
        };
        LogController controller = new LogController(LogControllerTestConfig.ECOLOGY.logQuery(),
                LogControllerTestConfig.ECOLOGY.logCommand(), LogControllerTestConfig.ECOLOGY.conditionQuery(),
                failing, LogControllerTestConfig.ECOLOGY.participantQuery(), LogControllerTestConfig.IMAGE_STORE,
                LogControllerTestConfig.ECOLOGY.participantRefCodec(), LogControllerTestConfig.ECOLOGY.zoneQuery());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("naturalist.currentNaturalistName", "patrick-way");
        MockHttpServletResponse response = new MockHttpServletResponse();
        ConcurrentModel model = new ConcurrentModel();

        String view = controller.patterns("insects|SPECIES|apis-mellifera", null, null, request, response, model);

        assertThat(view).isEqualTo("ecology/pattern");
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(model.getAttribute("pattern")).isInstanceOfSatisfying(LogViews.PatternPage.class,
                page -> assertThat(page.entries()).isZero());
    }

    @RegisterExtension
    static final NaturalistTestExtension database = LogControllerTestConfig.DATABASE;

    @Test
    void sighting_withAnInvalidSoilReading_rendersTheConditionsBoxWithoutIt() {
        ConditionQuery invalidReading = new ConditionQuery() {
            @Override
            public LogConditions forEntries(Collection<Sighting> sightings, Collection<Stakeout> stakeouts) {
                Map<SightingId, Conditions> bySighting = new HashMap<>();
                sightings.forEach(sighting -> bySighting.put(sighting.id(),
                        new Conditions(null, new Conditions.SoilReading(null, null, null, null))));
                return new LogConditions(bySighting, Map.of());
            }
        };
        LogController controller = new LogController(LogControllerTestConfig.ECOLOGY.logQuery(),
                LogControllerTestConfig.ECOLOGY.logCommand(), invalidReading,
                LogControllerTestConfig.ECOLOGY.patternQuery(), LogControllerTestConfig.ECOLOGY.participantQuery(),
                LogControllerTestConfig.IMAGE_STORE, LogControllerTestConfig.ECOLOGY.participantRefCodec(),
                LogControllerTestConfig.ECOLOGY.zoneQuery());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("naturalist.currentNaturalistName", "patrick-way");
        MockHttpServletResponse response = new MockHttpServletResponse();
        ConcurrentModel model = new ConcurrentModel();

        String view = controller.sighting(TestEcologyIdentifiers.Sightings.BeeOnBorage.id, null, request, response,
                model);

        assertThat(view).isEqualTo("ecology/sighting");
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(model.getAttribute("sighting")).isInstanceOfSatisfying(LogViews.SightingPage.class,
                page -> assertThat(page.conditions().soilTemperature()).isNull());
    }
}
