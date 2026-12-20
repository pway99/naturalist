package com.naturalist.arachnids;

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
 * An admin sees a Redescribe button on an arachnid order, family, genus or species page whose description is still the
 * placeholder, and posting it publishes the rank for the background worker to describe again and lands back on the
 * page with a notice. A rank with real text, or one the catalogue does not hold, is answered with a notice and nothing
 * is published. A DB-free, security-free {@code @WebMvcTest} slice: the admin flag is the {@code naturalistAdmin}
 * request attribute the app's header interceptor publishes, and the slice's events record what is published
 * ({@link ArachnidsControllerTestConfig#PUBLISHED}).
 */
@WebMvcTest
class ArachnidRedescribeWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = ArachnidsControllerTestConfig.DATABASE;

    private static final String ADMIN = "naturalistAdmin";

    private static final String BEING_WRITTEN = "The description is being written: refresh in a moment.";
    private static final String REFUSED = "That description is not a placeholder, so it was left as it is.";
    private static final String NOT_FOUND = "That rank is not in the catalogue.";

    private static final ArachnidOrderName ORDER = ArachnidOrderName.of("araneae");
    private static final ArachnidFamilyName FAMILY = ArachnidFamilyName.of("thomisidae");
    private static final ArachnidGenusName GENUS = ArachnidGenusName.of("misumessus");
    private static final ArachnidSpeciesName SPECIES = ArachnidSpeciesName.of("misumessus-oblongus");

    @Autowired
    MockMvc mockMvc;

    @AfterEach
    void clearBehaviour() {
        ArachnidsControllerTestConfig.PUBLISHED.clear();
    }

    /** Stores the placeholder as every seeded rank's description, as a rank a correction catalogued might hold it. */
    private static void placeholders() {
        TestGraph graph = TestGraph.create(ArachnidsControllerTestConfig.DATABASE);
        // EOL's and ecology's test contexts are both on this classpath and both provide a clock
        graph.context(ArachnidsTestContextInternal.class).fake(Clock.class, Clock.systemUTC());
        ArachnidQuery query = graph.get(ArachnidQuery.class);
        ArachnidCommand command = graph.get(ArachnidCommand.class);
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
        return "action=\"/admin/arachnids/" + ranks + "/" + name + "/redescribe\"";
    }

    @Test
    void everyRankPage_forAnAdmin_onAPlaceholder_showsTheRedescribeButton() throws Exception {
        placeholders();

        mockMvc.perform(get("/arachnids/orders/araneae").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(button("orders", "araneae"))));
        mockMvc.perform(get("/arachnids/families/thomisidae").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(button("families", "thomisidae"))));
        mockMvc.perform(get("/arachnids/genera/misumessus").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(button("genera", "misumessus"))));
        mockMvc.perform(get("/arachnids/misumessus-oblongus").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(button("species", "misumessus-oblongus"))));
    }

    @Test
    void aRankPage_forANonAdmin_onAPlaceholder_showsNoRedescribeButton() throws Exception {
        placeholders();

        mockMvc.perform(get("/arachnids/misumessus-oblongus"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Redescribe"))));
        mockMvc.perform(get("/arachnids/orders/araneae"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Redescribe"))));
    }

    @Test
    void aRankPage_forAnAdmin_withRealText_showsNoRedescribeButton() throws Exception {
        mockMvc.perform(get("/arachnids/misumessus-oblongus").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Redescribe"))));
        mockMvc.perform(get("/arachnids/genera/misumessus").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Redescribe"))));
    }

    @Test
    void aRankPage_showsTheNoticeTheRedirectCarried() throws Exception {
        mockMvc.perform(get("/arachnids/misumessus-oblongus").flashAttr("redescribeNotice", BEING_WRITTEN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(BEING_WRITTEN)));
    }

    @Test
    void redescribe_aPlaceholderOfEveryRank_publishesIt_andSaysItIsBeingWritten() throws Exception {
        placeholders();

        mockMvc.perform(post("/admin/arachnids/orders/araneae/redescribe"))
                .andExpect(redirectedUrl("/arachnids/orders/araneae"))
                .andExpect(flash().attribute("redescribeNotice", BEING_WRITTEN));
        mockMvc.perform(post("/admin/arachnids/families/thomisidae/redescribe"))
                .andExpect(redirectedUrl("/arachnids/families/thomisidae"))
                .andExpect(flash().attribute("redescribeNotice", BEING_WRITTEN));
        mockMvc.perform(post("/admin/arachnids/genera/misumessus/redescribe"))
                .andExpect(redirectedUrl("/arachnids/genera/misumessus"))
                .andExpect(flash().attribute("redescribeNotice", BEING_WRITTEN));
        mockMvc.perform(post("/admin/arachnids/species/misumessus-oblongus/redescribe"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/arachnids/misumessus-oblongus"))
                .andExpect(flash().attribute("redescribeNotice", BEING_WRITTEN));

        assertThat(ArachnidsControllerTestConfig.PUBLISHED).containsExactly(
                ArachnidRanksToDescribe.of(Set.of(ORDER)),
                ArachnidRanksToDescribe.of(Set.of(FAMILY)),
                ArachnidRanksToDescribe.of(Set.of(GENUS)),
                ArachnidRanksToDescribe.of(Set.of(SPECIES)));
    }

    @Test
    void redescribe_aRankWithRealText_isAnsweredNotAPlaceholderWithoutPublishing() throws Exception {
        mockMvc.perform(post("/admin/arachnids/species/misumessus-oblongus/redescribe"))
                .andExpect(redirectedUrl("/arachnids/misumessus-oblongus"))
                .andExpect(flash().attribute("redescribeNotice", REFUSED));
        mockMvc.perform(post("/admin/arachnids/families/thomisidae/redescribe"))
                .andExpect(redirectedUrl("/arachnids/families/thomisidae"))
                .andExpect(flash().attribute("redescribeNotice", REFUSED));

        assertThat(ArachnidsControllerTestConfig.PUBLISHED).isEmpty();
    }

    @Test
    void redescribe_anUncataloguedRank_isAnsweredNotFoundWithoutPublishing() throws Exception {
        mockMvc.perform(post("/admin/arachnids/orders/not-an-order/redescribe"))
                .andExpect(redirectedUrl("/arachnids/orders"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));
        mockMvc.perform(post("/admin/arachnids/families/not-a-family/redescribe"))
                .andExpect(redirectedUrl("/arachnids/families"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));
        mockMvc.perform(post("/admin/arachnids/genera/not-a-genus/redescribe"))
                .andExpect(redirectedUrl("/arachnids/orders"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));
        mockMvc.perform(post("/admin/arachnids/species/nowhere-nihil/redescribe"))
                .andExpect(redirectedUrl("/arachnids"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));
        mockMvc.perform(post("/admin/arachnids/species/Not A Name/redescribe"))
                .andExpect(redirectedUrl("/arachnids"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));

        assertThat(ArachnidsControllerTestConfig.PUBLISHED).isEmpty();
    }

    // one list per test: each request reads the catalogue once, and the select gate counts a test method's reads

    @Test
    void theOrderList_afterANotFoundRedirect_showsTheNotice() throws Exception {
        mockMvc.perform(get("/arachnids/orders").flashAttr("redescribeNotice", NOT_FOUND))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(NOT_FOUND)));
    }

    @Test
    void theFamilyList_afterANotFoundRedirect_showsTheNotice() throws Exception {
        mockMvc.perform(get("/arachnids/families").flashAttr("redescribeNotice", NOT_FOUND))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(NOT_FOUND)));
    }

    @Test
    void theSpeciesList_afterANotFoundRedirect_showsTheNotice() throws Exception {
        mockMvc.perform(get("/arachnids").flashAttr("redescribeNotice", NOT_FOUND))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(NOT_FOUND)));
    }
}
