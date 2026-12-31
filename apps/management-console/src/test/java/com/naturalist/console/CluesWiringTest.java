package com.naturalist.console;

import com.naturalist.catalog.GraphFocus;
import com.naturalist.catalog.OrganismPages;
import com.naturalist.catalog.RelationshipGraph;
import com.naturalist.clues.ClueQuery;
import com.naturalist.clues.ClueQueryImpl;
import com.naturalist.clues.Clues;
import com.naturalist.ddd.NamedValues;
import com.naturalist.resilience.ResilienceConfig.CircuitBreakerConfig;
import com.naturalist.resilience.ResilienceConfig.TimeoutClass;
import com.naturalist.resilience.ResilienceConfig.TimeoutConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The clues in the assembled app: every organism domain answers for its pages, and the lookup runs in its own strategy.
 * What is asserted is the wiring, so the time limits are wide: the in-memory doubles parse their JSON on first use, which
 * a slow machine does not do inside a visitor's second. The replaced beans also give this class a context, and so circuit
 * breakers, that no other test shares. {@code ResilienceConfigurationTest} pins the production values.
 */
@SpringBootTest
class CluesWiringTest {

    private static final Duration WIDE = Duration.ofSeconds(30);

    @Autowired
    WebApplicationContext context;

    @Autowired
    ClueQuery clues;

    @Autowired
    List<OrganismPages> organisms;

    @TestBean(name = "cluesLookupTimeout", methodName = "wideCluesTimeout")
    TimeoutConfig cluesTimeout;

    @TestBean(name = "catalogFanoutTimeout", methodName = "wideFanoutTimeout")
    TimeoutConfig fanoutTimeout;

    @TestBean(name = "catalogFanoutCircuitBreaker", methodName = "patientFanoutBreaker")
    CircuitBreakerConfig fanoutBreaker;

    static TimeoutConfig wideCluesTimeout() {
        return new TimeoutConfig(ClueQueryImpl.STRATEGY, WIDE, TimeoutClass.BACKGROUND);
    }

    static TimeoutConfig wideFanoutTimeout() {
        return new TimeoutConfig(RelationshipGraph.GRAPH_FANOUT, WIDE, TimeoutClass.BACKGROUND);
    }

    /** Opens for failures as the app's does, and never for slowness. */
    static CircuitBreakerConfig patientFanoutBreaker() {
        return new CircuitBreakerConfig(RelationshipGraph.GRAPH_FANOUT, 50.0f, WIDE, 80.0f, WIDE, 5);
    }

    @Test
    void everyOrganismDomainAnswersForItsPages() {
        assertThat(organisms)
                .extracting(pages -> pages.domain().value())
                .containsExactlyInAnyOrder("insects", "arachnids", "plants", "vertebrates");
    }

    /** The assembled path: EOL's records, the web's links and the catalogues, inside the strategy. */
    @Test
    void aCataloguedOrganism_hasItsClues() {
        Clues bee = clues.around(GraphFocus.of("insects/apis-mellifera"));

        assertThat(bee.complete()).isTrue();
        assertThat(bee.clues()).extracting(clue -> NamedValues.value(clue.answer().scientificName()))
                .containsExactly("Sceloporus occidentalis", "Trifolium repens", "Phidippus audax");
    }

    /** The route with the app's own linkers: what the naturalist app has no page for opens on its console page. */
    @Test
    void theRoute_linksEachAnswerToItsPage() throws Exception {
        MockMvcBuilders.webAppContextSetup(context).build()
                .perform(get("/api/v1/clues").param("focus", "insects/apis-mellifera"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.complete").value(true))
                .andExpect(jsonPath("$.clues[*].answer.url", contains("/vertebrates/sceloporus-occidentalis",
                        "/plants/trifolium-repens", "/arachnids/phidippus-audax")));
    }

    @Test
    void anEntryThatIsNoOrganism_hasNone_andTheLookupIsComplete() {
        assertThat(clues.around(GraphFocus.of("chemistry/aristolochic-acid")))
                .isEqualTo(new Clues(GraphFocus.of("chemistry/aristolochic-acid"), List.of(), true));
    }
}
