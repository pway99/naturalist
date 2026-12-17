package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.identification.RankDescriptionWriter;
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
 * An admin sees a Redescribe button on an order, family, genus or species page whose description is still the placeholder,
 * and posting it publishes the rank for the background worker to describe again and lands back on the page with a notice saying what
 * happened. A DB-free, security-free {@code @WebMvcTest} slice: the admin flag is the {@code naturalistAdmin} request
 * attribute the app's header interceptor publishes, and the slice's events record what is published ({@link InsectsControllerTestConfig#PUBLISHED}).
 */
@WebMvcTest
class InsectRedescribeWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = InsectsControllerTestConfig.DATABASE;

    private static final String ADMIN = "naturalistAdmin";

    private static final String BUTTON = "action=\"/admin/insects/%s/%s/redescribe\"";

    private static final String BEING_WRITTEN = "The description is being written: refresh in a moment.";
    private static final String REFUSED = "That description is not a placeholder, so it was left as it is.";
    private static final String NOT_FOUND = "That rank is not in the catalogue.";

    @Autowired
    MockMvc mockMvc;

    @AfterEach
    void clearBehaviour() {
        InsectsControllerTestConfig.PUBLISHED.clear();
    }

    @Test
    void familyPage_forAnAdmin_onAPlaceholder_showsTheRedescribeButton() throws Exception {
        mockMvc.perform(get("/insects/families/aeshnidae").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(BUTTON.formatted("families", "aeshnidae"))))
                .andExpect(content().string(containsString("Redescribe")));
    }

    @Test
    void familyPage_forANonAdmin_showsNoRedescribeButton() throws Exception {
        mockMvc.perform(get("/insects/families/aeshnidae"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Redescribe"))));
    }

    @Test
    void familyPage_forAnAdmin_withRealText_showsNoRedescribeButton() throws Exception {
        mockMvc.perform(get("/insects/families/papilionidae").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Redescribe"))));
    }

    @Test
    void orderPage_forAnAdmin_onAPlaceholder_showsTheRedescribeButton() throws Exception {
        mockMvc.perform(get("/insects/orders/odonata").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(BUTTON.formatted("orders", "odonata"))));
    }

    @Test
    void genusPage_forAnAdmin_onAPlaceholder_showsTheRedescribeButton() throws Exception {
        mockMvc.perform(get("/insects/genera/anax").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(BUTTON.formatted("genera", "anax"))));
    }

    @Test
    void familyPage_showsTheNoticeTheRedirectCarried() throws Exception {
        mockMvc.perform(get("/insects/families/papilionidae").flashAttr("redescribeNotice", BEING_WRITTEN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(BEING_WRITTEN)));
    }

    @Test
    void redescribe_publishesTheRank_andSaysItIsBeingWritten() throws Exception {
        mockMvc.perform(post("/admin/insects/families/aeshnidae/redescribe"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/families/aeshnidae"))
                .andExpect(flash().attribute("redescribeNotice", BEING_WRITTEN));

        assertThat(InsectsControllerTestConfig.PUBLISHED)
                .containsExactly(InsectRanksToDescribe.of(Set.of(InsectFamilyName.of("aeshnidae"))));
    }

    @Test
    void redescribe_orderAndGenus_redirectToTheirPages() throws Exception {
        mockMvc.perform(post("/admin/insects/orders/odonata/redescribe"))
                .andExpect(redirectedUrl("/insects/orders/odonata"))
                .andExpect(flash().attribute("redescribeNotice", BEING_WRITTEN));
        mockMvc.perform(post("/admin/insects/genera/anax/redescribe"))
                .andExpect(redirectedUrl("/insects/genera/anax"))
                .andExpect(flash().attribute("redescribeNotice", BEING_WRITTEN));

        assertThat(InsectsControllerTestConfig.PUBLISHED).containsExactly(
                InsectRanksToDescribe.of(Set.of(InsectOrderName.of("odonata"))),
                InsectRanksToDescribe.of(Set.of(InsectGenusName.of("anax"))));
    }

    @Test
    void ordersList_afterANotFoundRedirect_showsTheNotice() throws Exception {
        String notice = mockMvc.perform(post("/admin/insects/orders/not-an-order/redescribe"))
                .andExpect(redirectedUrl("/insects/orders"))
                .andReturn().getFlashMap().get("redescribeNotice").toString();

        mockMvc.perform(get("/insects/orders").flashAttr("redescribeNotice", notice))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(NOT_FOUND)));
        mockMvc.perform(get("/insects/families").flashAttr("redescribeNotice", notice))
                .andExpect(content().string(containsString(NOT_FOUND)));
        mockMvc.perform(get("/insects/genera").flashAttr("redescribeNotice", notice))
                .andExpect(content().string(containsString(NOT_FOUND)));
    }

    @Test
    void redescribe_anUncataloguedRank_isAnsweredNotFoundWithoutPublishing() throws Exception {
        mockMvc.perform(post("/admin/insects/orders/not-an-order/redescribe"))
                .andExpect(redirectedUrl("/insects/orders"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));
        mockMvc.perform(post("/admin/insects/families/not-a-family/redescribe"))
                .andExpect(redirectedUrl("/insects/families"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));
        mockMvc.perform(post("/admin/insects/genera/not-a-genus/redescribe"))
                .andExpect(redirectedUrl("/insects/genera"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));

        assertThat(InsectsControllerTestConfig.PUBLISHED).isEmpty();
    }

    @Test
    void redescribe_aRankWithRealText_isAnsweredNotAPlaceholderWithoutPublishing() throws Exception {
        mockMvc.perform(post("/admin/insects/families/papilionidae/redescribe"))
                .andExpect(redirectedUrl("/insects/families/papilionidae"))
                .andExpect(flash().attribute("redescribeNotice", REFUSED));

        assertThat(InsectsControllerTestConfig.PUBLISHED).isEmpty();
    }

    // ----- a species: only the admin's button ever queues one -----

    private static final InsectSpeciesName ANAX_JUNIUS = InsectSpeciesName.of("anax-junius");

    private static final String SPECIES_BUTTON = "action=\"/admin/insects/species/anax-junius/redescribe\"";

    /** Stores the placeholder as the species' description, as a species a correction catalogued might hold it. */
    private static void placeholderSpecies() {
        InsectSpeciesInfo species = InsectsControllerTestConfig.INSECTS.insectQuery().species().getByName(ANAX_JUNIUS)
                .orElseThrow();
        InsectsControllerTestConfig.INSECTS.insectCommand().species()
                .update(species.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));
    }

    @Test
    void speciesPage_forAnAdmin_onAPlaceholder_showsTheRedescribeButton() throws Exception {
        placeholderSpecies();

        mockMvc.perform(get("/insects/anax-junius").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(SPECIES_BUTTON)));
    }

    @Test
    void speciesPage_forANonAdmin_onAPlaceholder_showsNoRedescribeButton() throws Exception {
        placeholderSpecies();

        mockMvc.perform(get("/insects/anax-junius"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(SPECIES_BUTTON))));
    }

    @Test
    void speciesPage_forAnAdmin_withRealText_showsNoRedescribeButton() throws Exception {
        mockMvc.perform(get("/insects/anax-junius").requestAttr(ADMIN, Boolean.TRUE))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(SPECIES_BUTTON))));
    }

    @Test
    void redescribe_aPlaceholderSpecies_publishesIt_andSaysItIsBeingWritten() throws Exception {
        placeholderSpecies();

        mockMvc.perform(post("/admin/insects/species/anax-junius/redescribe"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/anax-junius"))
                .andExpect(flash().attribute("redescribeNotice", BEING_WRITTEN));

        assertThat(InsectsControllerTestConfig.PUBLISHED)
                .containsExactly(InsectRanksToDescribe.of(Set.of(ANAX_JUNIUS)));
    }

    @Test
    void redescribe_aSpeciesWithRealText_isAnsweredNotAPlaceholderWithoutPublishing() throws Exception {
        mockMvc.perform(post("/admin/insects/species/anax-junius/redescribe"))
                .andExpect(redirectedUrl("/insects/anax-junius"))
                .andExpect(flash().attribute("redescribeNotice", REFUSED));

        assertThat(InsectsControllerTestConfig.PUBLISHED).isEmpty();
    }

    @Test
    void redescribe_anUncataloguedSpecies_isAnsweredNotFoundOnTheSpeciesList() throws Exception {
        String notice = mockMvc.perform(post("/admin/insects/species/nowhere-nihil/redescribe"))
                .andExpect(redirectedUrl("/insects/species"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND))
                .andReturn().getFlashMap().get("redescribeNotice").toString();
        mockMvc.perform(post("/admin/insects/species/Not A Name/redescribe"))
                .andExpect(redirectedUrl("/insects/species"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));

        assertThat(InsectsControllerTestConfig.PUBLISHED).isEmpty();
        mockMvc.perform(get("/insects/species").flashAttr("redescribeNotice", notice))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(NOT_FOUND)));
    }
}
