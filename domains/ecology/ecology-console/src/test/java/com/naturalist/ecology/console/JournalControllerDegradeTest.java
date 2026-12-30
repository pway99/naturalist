package com.naturalist.ecology.console;

import com.naturalist.ecology.journal.ConditionQuery;
import com.naturalist.ecology.journal.Conditions;
import com.naturalist.ecology.journal.JournalConditions;
import com.naturalist.ecology.journal.JournalEntry;
import com.naturalist.ecology.journal.JournalQuery;
import com.naturalist.ecology.journal.JournalTimeline;
import com.naturalist.ecology.journal.Pattern;
import com.naturalist.ecology.journal.PatternQuery;
import com.naturalist.ecology.journal.PatternSubject;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.spring.console.ConsoleSliceTemplates;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.StakeoutFindId;
import com.naturalist.ecology.journal.Stakeout;
import com.naturalist.ecology.journal.StakeoutFind;
import com.naturalist.ecology.journal.StakeoutInfo;
import com.naturalist.zone.TestZoneIdentifiers;
import com.naturalist.zone.ZoneQuery;
import gg.jte.output.StringOutput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import com.naturalist.data.NaturalistTestExtension;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.ui.ConcurrentModel;
import org.springframework.util.LinkedMultiValueMap;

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

    /** A stored row whose find cannot be read: its stakeout is left out of the list and has no page. */
    @Test
    void aStakeoutWithAFindThatCannotBeRead_isLeftOutOrNotFound_andNoPageThrows() {
        StakeoutInfo info = StakeoutInfo.ofZone(TestEcologyIdentifiers.Naturalists.Patrick.name,
                Instant.parse("2026-06-01T17:00:00Z"), Duration.ofMinutes(10), TestZoneIdentifiers.Zone.Backyard.id,
                null, null);
        Stakeout broken = Stakeout.of(info, List.of(new StakeoutFind(StakeoutFindId.create(), info.id(), null)));
        JournalController controller = new JournalController(holding(broken),
                JournalControllerTestConfig.ECOLOGY.journalCommand(), JournalControllerTestConfig.ECOLOGY.conditionQuery(),
                JournalControllerTestConfig.ECOLOGY.patternQuery(), JournalControllerTestConfig.ECOLOGY.participantQuery(),
                JournalControllerTestConfig.IMAGE_STORE, JournalControllerTestConfig.ECOLOGY.participantRefCodec(),
                JournalControllerTestConfig.ECOLOGY.zoneQuery(),
                JournalControllerTestConfig.ECOLOGY.identificationCommand());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("naturalist.currentNaturalistName", "patrick-way");
        ConcurrentModel list = new ConcurrentModel();
        MockHttpServletResponse page = new MockHttpServletResponse();
        MockHttpServletResponse edit = new MockHttpServletResponse();

        controller.list(null, null, request, list);
        String pageView = controller.stakeout(info.id(), request, page, new ConcurrentModel());
        String editView = controller.editStakeoutForm(info.id(), request, edit, new ConcurrentModel());

        assertThat(list.getAttribute("journal")).isInstanceOfSatisfying(JournalViews.JournalPage.class,
                journal -> assertThat(journal.rows()).isEmpty());
        assertThat(List.of(pageView, editView)).containsOnly("ecology/not-found");
        assertThat(List.of(page.getStatus(), edit.getStatus())).containsOnly(404);
    }

    /** A garden that cannot be read is not a garden with no zones: the form does not say to add one. */
    @Test
    void zoneStakeoutForm_whenTheZonesCannotBeRead_saysSo_andNeverToAddOne() {
        ZoneQuery failing = port(ZoneQuery.class, (proxy, method, args) -> {
            throw new IllegalStateException("the garden is down");
        });
        JournalController controller = new JournalController(JournalControllerTestConfig.ECOLOGY.journalQuery(),
                JournalControllerTestConfig.ECOLOGY.journalCommand(),
                JournalControllerTestConfig.ECOLOGY.conditionQuery(),
                JournalControllerTestConfig.ECOLOGY.patternQuery(),
                JournalControllerTestConfig.ECOLOGY.participantQuery(), JournalControllerTestConfig.IMAGE_STORE,
                JournalControllerTestConfig.ECOLOGY.participantRefCodec(), failing,
                JournalControllerTestConfig.ECOLOGY.identificationCommand());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("naturalist.currentNaturalistName", "patrick-way");
        ConcurrentModel blank = new ConcurrentModel();
        ConcurrentModel refused = new ConcurrentModel();

        String view = controller.newZoneStakeout(null, request, blank);
        controller.recordZoneStakeout(new LinkedMultiValueMap<>(), request, new MockHttpServletResponse(), refused);

        assertThat(List.of(rendered(view, blank), rendered(view, refused))).allSatisfy(html -> assertThat(html)
                .contains("Your zones can't be shown just now. Try again in a moment.")
                .doesNotContain("Add a zone", "has no zones"));
    }

    private static String rendered(String view, ConcurrentModel model) {
        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render(view + ".jte", model.asMap(), output);
        return output.toString();
    }

    /** The journal's reads, answering only {@code stakeout} where a stakeout or the timeline is asked for. */
    private static JournalQuery holding(Stakeout stakeout) {
        JournalQuery real = JournalControllerTestConfig.ECOLOGY.journalQuery();
        JournalQuery.StakeoutQuery stakeouts = port(JournalQuery.StakeoutQuery.class,
                (proxy, method, args) -> Optional.of(stakeout));
        JournalQuery.TimelineQuery timeline = port(JournalQuery.TimelineQuery.class,
                (proxy, method, args) -> new JournalTimeline(List.of(new JournalEntry.OfStakeout(stakeout)), null));
        return port(JournalQuery.class, (proxy, method, args) -> switch (method.getName()) {
            case "stakeouts" -> stakeouts;
            case "timeline" -> timeline;
            case "identifications" -> real.identifications();
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    private static <Q> Q port(Class<Q> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }
}
