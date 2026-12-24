package com.naturalist.plants;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.fieldnotes.Description;
import com.naturalist.test.context.TestGraph;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * An admin sees a Redescribe button on a plant order, family, genus or species page whose description is still the
 * placeholder, and posting it publishes the rank for the background worker to describe again and lands back on the
 * page with a notice. A rank with real text, or one the catalogue does not hold, is answered with a notice and nothing
 * is published. A DB-free, security-free {@code @WebMvcTest} slice: the admin flag is the {@code naturalistAdmin}
 * request attribute the app's header interceptor publishes, and the slice's events record what is requested
 * ({@link PlantsControllerTestConfig#REQUESTED}).
 */
@WebMvcTest
class PlantRedescribeWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = PlantsControllerTestConfig.DATABASE;

    private static final String ADMIN = "naturalistAdmin";

    private static final String BEING_WRITTEN = "The description is being written: refresh in a moment.";
    private static final String REFUSED = "That description is not a placeholder, so it was left as it is.";
    private static final String NOT_FOUND = "That rank is not in the catalogue.";

    private static final PlantOrderName ORDER = PlantOrderName.of("lamiales");
    private static final PlantFamilyName FAMILY = PlantFamilyName.of("lamiaceae");
    private static final PlantGenusName GENUS = PlantGenusName.of("thymus");
    private static final PlantSpeciesName SPECIES = PlantSpeciesName.of("aristolochia-californica");

    @Autowired
    MockMvc mockMvc;

    @AfterEach
    void clearBehaviour() {
        PlantsControllerTestConfig.REQUESTED.clear();
    }

    /** Stores the placeholder as every seeded rank's description, as a rank a correction catalogued might hold it. */
    private static void placeholders() {
        TestGraph graph = TestGraph.create(PlantsControllerTestConfig.DATABASE);
        // EOL's and ecology's test contexts are both on this classpath and both provide a clock
        graph.context(PlantsTestContextInternal.class).fake(Clock.class, Clock.systemUTC());
        PlantQuery query = graph.get(PlantQuery.class);
        PlantCommand command = graph.get(PlantCommand.class);
        command.orders().update(query.orders().getByName(ORDER).orElseThrow()
                .withDescription(Description.PLACEHOLDER));
        command.families().update(query.families().getByName(FAMILY).orElseThrow()
                .withDescription(Description.PLACEHOLDER));
        command.genera().update(query.genera().getByName(GENUS).orElseThrow()
                .withDescription(Description.PLACEHOLDER));
        command.species().update(query.species().getByName(SPECIES).orElseThrow()
                .withDescription(Description.PLACEHOLDER));
    }

    private static String button(String ranks, String name) {
        return "action=\"/admin/plants/" + ranks + "/" + name + "/redescribe\"";
    }

    @Test
    void everyRankPage_forAnAdmin_onAPlaceholder_showsTheRedescribeButton() throws Exception {
        placeholders();

        mockMvc.perform(get("/plants/orders/lamiales").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(button("orders", "lamiales"))));
        mockMvc.perform(get("/plants/families/lamiaceae").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(button("families", "lamiaceae"))));
        mockMvc.perform(get("/plants/genera/thymus").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(button("genera", "thymus"))));
        mockMvc.perform(get("/plants/aristolochia-californica").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(button("species", "aristolochia-californica"))));
    }

    @Test
    void aRankPage_forANonAdmin_onAPlaceholder_showsNoRedescribeButton() throws Exception {
        placeholders();

        mockMvc.perform(get("/plants/aristolochia-californica"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Redescribe"))));
        mockMvc.perform(get("/plants/orders/lamiales"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Redescribe"))));
    }

    @Test
    void aRankPage_forAnAdmin_withRealText_showsNoRedescribeButton() throws Exception {
        mockMvc.perform(get("/plants/aristolochia-californica").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Redescribe"))));
        mockMvc.perform(get("/plants/genera/thymus").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Redescribe"))));
    }

    @Test
    void aRankPage_showsTheNoticeTheRedirectCarried() throws Exception {
        mockMvc.perform(get("/plants/aristolochia-californica").flashAttr("redescribeNotice", BEING_WRITTEN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(BEING_WRITTEN)));
    }

    @Test
    void redescribe_aPlaceholderOfEveryRank_publishesIt_andSaysItIsBeingWritten() throws Exception {
        placeholders();

        mockMvc.perform(post("/admin/plants/orders/lamiales/redescribe"))
                .andExpect(redirectedUrl("/plants/orders/lamiales"))
                .andExpect(flash().attribute("redescribeNotice", BEING_WRITTEN));
        mockMvc.perform(post("/admin/plants/families/lamiaceae/redescribe"))
                .andExpect(redirectedUrl("/plants/families/lamiaceae"))
                .andExpect(flash().attribute("redescribeNotice", BEING_WRITTEN));
        mockMvc.perform(post("/admin/plants/genera/thymus/redescribe"))
                .andExpect(redirectedUrl("/plants/genera/thymus"))
                .andExpect(flash().attribute("redescribeNotice", BEING_WRITTEN));
        mockMvc.perform(post("/admin/plants/species/aristolochia-californica/redescribe"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/plants/aristolochia-californica"))
                .andExpect(flash().attribute("redescribeNotice", BEING_WRITTEN));

        assertThat(PlantsControllerTestConfig.REQUESTED).containsExactly(
                PlantRanksToDescribe.of(Set.of(ORDER)),
                PlantRanksToDescribe.of(Set.of(FAMILY)),
                PlantRanksToDescribe.of(Set.of(GENUS)),
                PlantRanksToDescribe.of(Set.of(SPECIES)));
    }

    @Test
    void redescribe_aRankWithRealText_isAnsweredNotAPlaceholderWithoutPublishing() throws Exception {
        mockMvc.perform(post("/admin/plants/species/aristolochia-californica/redescribe"))
                .andExpect(redirectedUrl("/plants/aristolochia-californica"))
                .andExpect(flash().attribute("redescribeNotice", REFUSED));
        mockMvc.perform(post("/admin/plants/families/lamiaceae/redescribe"))
                .andExpect(redirectedUrl("/plants/families/lamiaceae"))
                .andExpect(flash().attribute("redescribeNotice", REFUSED));

        assertThat(PlantsControllerTestConfig.REQUESTED).isEmpty();
    }

    @Test
    void redescribe_anUncataloguedRank_isAnsweredNotFoundWithoutPublishing() throws Exception {
        mockMvc.perform(post("/admin/plants/orders/not-an-order/redescribe"))
                .andExpect(redirectedUrl("/plants/orders"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));
        mockMvc.perform(post("/admin/plants/families/not-a-family/redescribe"))
                .andExpect(redirectedUrl("/plants/families"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));
        mockMvc.perform(post("/admin/plants/genera/not-a-genus/redescribe"))
                .andExpect(redirectedUrl("/plants/orders"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));
        mockMvc.perform(post("/admin/plants/species/nowhere-nihil/redescribe"))
                .andExpect(redirectedUrl("/plants/species"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));
        mockMvc.perform(post("/admin/plants/species/Not A Name/redescribe"))
                .andExpect(redirectedUrl("/plants/species"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));

        assertThat(PlantsControllerTestConfig.REQUESTED).isEmpty();
    }

    // one list per test: each request reads the catalogue once, and the select gate counts a test method's reads

    // The order list shows the notice through the same three lines; it has no slice test here because rendering it
    // reads the first page of orders twice (orderList's page and catalogCladeRoot's walk), which the select gate
    // reports: an existing defect of that page, left for its own change.

    @Test
    void theFamilyList_afterANotFoundRedirect_showsTheNotice() throws Exception {
        mockMvc.perform(get("/plants/families").flashAttr("redescribeNotice", NOT_FOUND))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(NOT_FOUND)));
    }

    @Test
    void theSpeciesList_afterANotFoundRedirect_showsTheNotice() throws Exception {
        mockMvc.perform(get("/plants/species").flashAttr("redescribeNotice", NOT_FOUND))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(NOT_FOUND)));
    }
}
