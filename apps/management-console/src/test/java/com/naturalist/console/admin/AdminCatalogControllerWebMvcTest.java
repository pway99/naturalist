package com.naturalist.console.admin;

import com.naturalist.authority.eol.hierarchy.EolHierarchyChanged;
import com.naturalist.ddd.DomainEvent;
import com.naturalist.events.DomainEvents;
import com.naturalist.observability.Constraints;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end render + auth assertions for {@code /admin/catalog}
 * (admin-console plan view 3, M2).
 *
 * <p>Anchors the acceptance criteria from
 * {@code docs/plans/admin-console.md}: an ADMIN-authenticated GET renders
 * a 200 page that lists every {@code CatalogContribution} and
 * {@code EntityReferences} provider under its {@code DomainId} heading;
 * an anonymous GET is bounced to the login page by the existing security
 * chain. Plants is the only domain with a wired contribution and provider
 * today ({@code PlantsCatalogContribution}, {@code PlantsCompoundReferences}
 * for {@code CompoundName}); chemistry and insects are registered domains
 * with no current contribution or provider, so they exercise the
 * "registered domain renders an empty section" branch the milestone plan
 * calls out.
 */
@SpringBootTest
class AdminCatalogControllerWebMvcTest {

    @Autowired
    WebApplicationContext context;

    @Autowired
    DomainEvents events;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    void anonymous_catalog_redirectsToLogin() throws Exception {
        mockMvc.perform(get("/admin/catalog"))
                .andExpect(status().is3xxRedirection())
                .andExpect(result ->
                        assertThat(result.getResponse().getRedirectedUrl()).contains("/login"));
    }

    @Test
    void admin_catalog_rendersOk() throws Exception {
        mockMvc.perform(get("/admin/catalog").with(user("naturalist").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/html"));
    }

    @Test
    void admin_catalog_groupsByRegisteredDomainSlug() throws Exception {
        String html = render();

        int chemistryAt = html.indexOf(">chemistry</h2>");
        int insectsAt = html.indexOf(">insects</h2>");
        int plantsAt = html.indexOf(">plants</h2>");

        assertThat(chemistryAt).as("chemistry heading").isGreaterThan(-1);
        assertThat(insectsAt).as("insects heading, ordered after chemistry").isGreaterThan(chemistryAt);
        assertThat(plantsAt).as("plants heading, ordered after insects").isGreaterThan(insectsAt);
    }

    @Test
    void admin_catalog_listsContributionAndProviderUnderPlants() throws Exception {
        String html = render();

        int plantsAt = html.indexOf(">plants</h2>");
        assertThat(plantsAt).isGreaterThan(-1);
        String plantsSection = html.substring(plantsAt);

        assertThat(plantsSection)
                .contains("PlantsCatalogContribution")
                .contains("com.naturalist.plants.catalog.PlantsCatalogContribution");
        assertThat(plantsSection)
                .contains("PlantsCompoundReferences")
                .contains("com.naturalist.plants.catalog.PlantsCompoundReferences")
                .contains("CompoundName");
    }

    @Test
    void admin_catalog_navMarksCatalogAsCurrent() throws Exception {
        String html = render();

        assertThat(html).contains("href=\"/admin/catalog\" aria-current=\"page\"");
    }

    @Test
    void refresh_publishesEolHierarchyChangedAndRedirects() throws Exception {
        CountDownLatch received = new CountDownLatch(1);
        events.subscribe(EolHierarchyChanged.class, event -> received.countDown());

        mockMvc.perform(post("/admin/tree-of-life/refresh").with(csrf())
                .with(user("naturalist").roles("ADMIN")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/admin/catalog?refreshed"));

        assertThat(received.await(10, TimeUnit.SECONDS)).as("EolHierarchyChanged delivered").isTrue();
    }

    @Test
    void refresh_withoutCsrf_isRefused() throws Exception {
        AtomicInteger received = new AtomicInteger();
        CountDownLatch sentinelSeen = new CountDownLatch(1);
        AtomicBoolean active = new AtomicBoolean(true);
        events.subscribe(EolHierarchyChanged.class, event -> {
            if (active.get()) {
                received.incrementAndGet();
            }
        });
        events.subscribe(Sentinel.class, event -> sentinelSeen.countDown());

        mockMvc.perform(post("/admin/tree-of-life/refresh")
                .with(user("naturalist").roles("ADMIN")))
                .andExpect(status().isForbidden());

        // delivery is in order: once the sentinel arrives, any EolHierarchyChanged would have arrived before it
        events.publish(new Sentinel());
        assertThat(sentinelSeen.await(10, TimeUnit.SECONDS)).as("sentinel delivered").isTrue();
        active.set(false);
        assertThat(received.get()).as("nothing published").isZero();
    }

    /** A test-local event, published after the one under test to learn that the bus has caught up. */
    record Sentinel() implements DomainEvent {
        @Override
        public Consumer<Constraints> invariants() {
            return c -> {
            };
        }
    }

    @Test
    void admin_catalog_offersTheRefreshForm() throws Exception {
        assertThat(render())
                .contains("action=\"/admin/tree-of-life/refresh\"")
                .contains("Refresh tree of life");
    }

    @Test
    void admin_catalog_offersTheEolPageBackfill() throws Exception {
        assertThat(render())
                .contains("action=\"/admin/eol/pages/backfill\"")
                .contains("Backfill EOL pages");
    }

    @Test
    void backfill_anonymous_isSentToLogin() throws Exception {
        mockMvc.perform(post("/admin/eol/pages/backfill").with(csrf()))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void backfill_withoutCsrf_isForbidden() throws Exception {
        mockMvc.perform(post("/admin/eol/pages/backfill").with(user("naturalist").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void backfill_aNaturalist_isForbidden() throws Exception {
        mockMvc.perform(post("/admin/eol/pages/backfill").with(user("naturalist").roles("NATURALIST")).with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void backfill_anAdmin_returnsToTheCatalog_withWhatItDid() throws Exception {
        Object report = mockMvc.perform(post("/admin/eol/pages/backfill")
                .with(user("naturalist").roles("ADMIN")).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/catalog"))
                .andReturn().getFlashMap().get("backfill");

        // every seed rank already holds its page, so the shared seed is left as it was
        assertThat(report).asString().startsWith("0 pages written");
    }

    @Test
    void admin_catalog_afterABackfill_showsItsNotice() throws Exception {
        String html = mockMvc.perform(get("/admin/catalog").flashAttr("backfill", "No release is imported.")
                .with(user("naturalist").roles("ADMIN")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("<p>No release is imported.</p>");
    }

    @Test
    void admin_catalog_afterRefresh_confirms() throws Exception {
        String html = mockMvc.perform(get("/admin/catalog?refreshed")
                .with(user("naturalist").roles("ADMIN")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("Tree of life refresh requested");
    }

    private String render() throws Exception {
        return mockMvc.perform(get("/admin/catalog")
                .with(user("naturalist").roles("ADMIN")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }
}
