package com.naturalist.vertebrates;

import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.ParameterizedTest;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.fieldnotes.Description;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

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
 * An admin sees a Redescribe button on a vertebrate order, family, genus or species page whose description is still the
 * placeholder, and posting it publishes the rank for the background worker to describe again and lands back on the
 * page with a notice. A rank with real text, or one the catalogue does not hold, is answered with a notice and nothing
 * is published. A DB-free, security-free {@code @WebMvcTest} slice: the admin flag is the {@code naturalistAdmin}
 * request attribute the app's header interceptor publishes, and the slice's events record what is requested
 * ({@link VertebratesControllerTestConfig#REQUESTED}).
 */
@WebMvcTest
class VertebrateRedescribeWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = VertebratesControllerTestConfig.DATABASE;

    private static final String ADMIN = "naturalistAdmin";

    private static final String BEING_WRITTEN = "The description is being written: refresh in a moment.";
    private static final String REFUSED = "That description is not a placeholder, so it was left as it is.";
    private static final String NOT_FOUND = "That rank is not in the catalogue.";

    private static final VertebrateOrderName ORDER = VertebrateOrderName.of("squamata");
    private static final VertebrateFamilyName FAMILY = VertebrateFamilyName.of("phrynosomatidae");
    private static final VertebrateGenusName GENUS = VertebrateGenusName.of("sceloporus");
    private static final VertebrateSpeciesName SPECIES = VertebrateSpeciesName.of("sceloporus-occidentalis");

    @Autowired
    MockMvc mockMvc;

    @AfterEach
    void clearBehaviour() {
        VertebratesControllerTestConfig.REQUESTED.clear();
    }

    /** Stores the placeholder as every seeded rank's description, as a rank a correction catalogued might hold it. */
    private static void placeholders() {
        VertebrateQuery query = VertebratesTestContext.create(database).vertebrateQuery();
        database.getNamed(VertebrateOrderTestEntitySource.class).update(query.orders().getByName(ORDER).orElseThrow()
                .withDescription(Description.PLACEHOLDER));
        database.getNamed(VertebrateFamilyTestEntitySource.class).update(query.families().getByName(FAMILY).orElseThrow()
                .withDescription(Description.PLACEHOLDER));
        database.getNamed(VertebrateGenusTestEntitySource.class).update(query.genera().getByName(GENUS).orElseThrow()
                .withDescription(Description.PLACEHOLDER));
        database.getNamed(VertebrateSpeciesTestEntitySource.class).update(query.species().getByName(SPECIES).orElseThrow()
                .withDescription(Description.PLACEHOLDER));
    }

    private static String button(String ranks, String name) {
        return "action=\"/admin/vertebrates/" + ranks + "/" + name + "/redescribe\"";
    }

    @Test
    void everyRankPage_forAnAdmin_onAPlaceholder_showsTheRedescribeButton() throws Exception {
        placeholders();

        mockMvc.perform(get("/vertebrates/orders/squamata").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(button("orders", "squamata"))));
        mockMvc.perform(get("/vertebrates/families/phrynosomatidae").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(button("families", "phrynosomatidae"))));
        mockMvc.perform(get("/vertebrates/genera/sceloporus").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(button("genera", "sceloporus"))));
        mockMvc.perform(get("/vertebrates/sceloporus-occidentalis").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(button("species", "sceloporus-occidentalis"))));
    }

    @Test
    void aRankPage_forANonAdmin_onAPlaceholder_showsNoRedescribeButton() throws Exception {
        placeholders();

        mockMvc.perform(get("/vertebrates/sceloporus-occidentalis"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Redescribe"))));
        mockMvc.perform(get("/vertebrates/orders/squamata"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Redescribe"))));
    }

    @Test
    void aRankPage_forAnAdmin_withRealText_showsNoRedescribeButton() throws Exception {
        mockMvc.perform(get("/vertebrates/sceloporus-occidentalis").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Redescribe"))));
        mockMvc.perform(get("/vertebrates/genera/sceloporus").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Redescribe"))));
    }

    @Test
    void aRankPage_showsTheNoticeTheRedirectCarried() throws Exception {
        mockMvc.perform(get("/vertebrates/sceloporus-occidentalis").flashAttr("redescribeNotice", BEING_WRITTEN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(BEING_WRITTEN)));
    }

    @Test
    void redescribe_aPlaceholderOfEveryRank_publishesIt_andSaysItIsBeingWritten() throws Exception {
        placeholders();

        mockMvc.perform(post("/admin/vertebrates/orders/squamata/redescribe"))
                .andExpect(redirectedUrl("/vertebrates/orders/squamata"))
                .andExpect(flash().attribute("redescribeNotice", BEING_WRITTEN));
        mockMvc.perform(post("/admin/vertebrates/families/phrynosomatidae/redescribe"))
                .andExpect(redirectedUrl("/vertebrates/families/phrynosomatidae"))
                .andExpect(flash().attribute("redescribeNotice", BEING_WRITTEN));
        mockMvc.perform(post("/admin/vertebrates/genera/sceloporus/redescribe"))
                .andExpect(redirectedUrl("/vertebrates/genera/sceloporus"))
                .andExpect(flash().attribute("redescribeNotice", BEING_WRITTEN));
        mockMvc.perform(post("/admin/vertebrates/species/sceloporus-occidentalis/redescribe"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/vertebrates/sceloporus-occidentalis"))
                .andExpect(flash().attribute("redescribeNotice", BEING_WRITTEN));

        assertThat(VertebratesControllerTestConfig.REQUESTED).containsExactly(
                VertebrateRanksToDescribe.of(Set.of(ORDER)),
                VertebrateRanksToDescribe.of(Set.of(FAMILY)),
                VertebrateRanksToDescribe.of(Set.of(GENUS)),
                VertebrateRanksToDescribe.of(Set.of(SPECIES)));
    }

    @Test
    void redescribe_aRankWithRealText_isAnsweredNotAPlaceholderWithoutPublishing() throws Exception {
        mockMvc.perform(post("/admin/vertebrates/species/sceloporus-occidentalis/redescribe"))
                .andExpect(redirectedUrl("/vertebrates/sceloporus-occidentalis"))
                .andExpect(flash().attribute("redescribeNotice", REFUSED));
        mockMvc.perform(post("/admin/vertebrates/families/phrynosomatidae/redescribe"))
                .andExpect(redirectedUrl("/vertebrates/families/phrynosomatidae"))
                .andExpect(flash().attribute("redescribeNotice", REFUSED));

        assertThat(VertebratesControllerTestConfig.REQUESTED).isEmpty();
    }

    @Test
    void redescribe_anUncataloguedRank_isAnsweredNotFoundWithoutPublishing() throws Exception {
        mockMvc.perform(post("/admin/vertebrates/orders/not-an-order/redescribe"))
                .andExpect(redirectedUrl("/vertebrates/orders"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));
        mockMvc.perform(post("/admin/vertebrates/families/not-a-family/redescribe"))
                .andExpect(redirectedUrl("/vertebrates/families"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));
        mockMvc.perform(post("/admin/vertebrates/genera/not-a-genus/redescribe"))
                .andExpect(redirectedUrl("/vertebrates/genera"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));
        mockMvc.perform(post("/admin/vertebrates/species/nowhere-nihil/redescribe"))
                .andExpect(redirectedUrl("/vertebrates"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));
        mockMvc.perform(post("/admin/vertebrates/species/Not A Name/redescribe"))
                .andExpect(redirectedUrl("/vertebrates"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));

        assertThat(VertebratesControllerTestConfig.REQUESTED).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"/vertebrates", "/vertebrates/orders", "/vertebrates/families", "/vertebrates/genera"})
    void theListANotFoundLandsOn_showsTheNotice(String list) throws Exception {
        mockMvc.perform(get(list).flashAttr("redescribeNotice", NOT_FOUND))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(NOT_FOUND)));
    }
}
