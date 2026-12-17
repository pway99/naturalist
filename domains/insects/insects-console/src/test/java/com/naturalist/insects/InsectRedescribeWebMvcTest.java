package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.identification.RankDescriptionWriter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;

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
 * An admin sees a Redescribe button on an order, family or genus page whose description is still the placeholder,
 * and posting it has the command write the description again and lands back on the page with a notice saying what
 * happened. A DB-free, security-free {@code @WebMvcTest} slice: the admin flag is the {@code naturalistAdmin} request
 * attribute the app's header interceptor publishes, and the command is the real one but for {@code descriptions()},
 * which answers what each test sets ({@link InsectsControllerTestConfig#redescribe}).
 */
@WebMvcTest
class InsectRedescribeWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = InsectsControllerTestConfig.DATABASE;

    private static final String ADMIN = "naturalistAdmin";

    private static final String BUTTON = "action=\"/admin/insects/%s/%s/redescribe\"";

    private static final String SUCCESS = "Rewrote the description from the Encyclopedia of Life.";
    private static final String REFUSED = "That description is not a placeholder, so it was left as it is.";
    private static final String NOT_FOUND = "That rank is not in the catalogue.";
    private static final String NOT_WRITTEN = "The description could not be written, so the placeholder stays.";

    @Autowired
    MockMvc mockMvc;

    @AfterEach
    void clearBehaviour() {
        InsectsControllerTestConfig.redescribe = rank -> {
            throw new IllegalStateException("no redescribe behaviour set");
        };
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
        mockMvc.perform(get("/insects/families/papilionidae").flashAttr("redescribeNotice", SUCCESS))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(SUCCESS)));
    }

    @Test
    void redescribe_family_redirectsToItsPageWithTheSuccessNotice() throws Exception {
        List<InsectRankName> asked = new ArrayList<>();
        InsectsControllerTestConfig.redescribe = rank -> {
            asked.add(rank);
            return RankDescriptionWriter.FALLBACK_DESCRIPTION;
        };

        mockMvc.perform(post("/admin/insects/families/aeshnidae/redescribe"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/insects/families/aeshnidae"))
                .andExpect(flash().attribute("redescribeNotice", SUCCESS));

        assertThat(asked).containsExactly(InsectFamilyName.of("aeshnidae"));
    }

    @Test
    void redescribe_orderAndGenus_redirectToTheirPages() throws Exception {
        InsectsControllerTestConfig.redescribe = rank -> RankDescriptionWriter.FALLBACK_DESCRIPTION;

        mockMvc.perform(post("/admin/insects/orders/odonata/redescribe"))
                .andExpect(redirectedUrl("/insects/orders/odonata"))
                .andExpect(flash().attribute("redescribeNotice", SUCCESS));
        mockMvc.perform(post("/admin/insects/genera/anax/redescribe"))
                .andExpect(redirectedUrl("/insects/genera/anax"))
                .andExpect(flash().attribute("redescribeNotice", SUCCESS));
    }

    @Test
    void redescribe_refusedAtSave_whileTheRankIsStillAPlaceholder_saysItWasNotWritten() throws Exception {
        InsectsControllerTestConfig.redescribe = rank -> {
            throw new InvariantViolationException("test", List.of());
        };

        mockMvc.perform(post("/admin/insects/families/aeshnidae/redescribe"))
                .andExpect(redirectedUrl("/insects/families/aeshnidae"))
                .andExpect(flash().attribute("redescribeNotice", NOT_WRITTEN));
    }

    @Test
    void redescribe_refusedAsNotCatalogued_isAnsweredNotFoundFromTheRefusalAlone() throws Exception {
        // aeshnidae is in the catalogue: only the refusal's type, never a second read, says it is gone
        InsectsControllerTestConfig.redescribe = rank -> {
            throw new RankNotCataloguedException("redescribe", List.of());
        };

        mockMvc.perform(post("/admin/insects/families/aeshnidae/redescribe"))
                .andExpect(redirectedUrl("/insects/families"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));
    }

    @Test
    void redescribe_refusedAsNotAPlaceholder_isAnsweredNotAPlaceholderFromTheRefusalAlone() throws Exception {
        // aeshnidae still holds the placeholder: only the refusal's type, never a second read, says it is not one
        InsectsControllerTestConfig.redescribe = rank -> {
            throw new DescriptionNotAPlaceholderException("redescribe", List.of());
        };

        mockMvc.perform(post("/admin/insects/families/aeshnidae/redescribe"))
                .andExpect(redirectedUrl("/insects/families/aeshnidae"))
                .andExpect(flash().attribute("redescribeNotice", REFUSED));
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
    void redescribe_notWritten_redirectsWithTheNotWrittenNotice() throws Exception {
        InsectsControllerTestConfig.redescribe = rank -> {
            throw new DescriptionNotWrittenException("redescribe", List.of());
        };

        mockMvc.perform(post("/admin/insects/families/aeshnidae/redescribe"))
                .andExpect(redirectedUrl("/insects/families/aeshnidae"))
                .andExpect(flash().attribute("redescribeNotice", NOT_WRITTEN));
    }

    @Test
    void redescribe_anUncataloguedRank_isAnsweredNotFoundWithoutCallingTheCommand() throws Exception {
        List<InsectRankName> asked = new ArrayList<>();
        InsectsControllerTestConfig.redescribe = rank -> {
            asked.add(rank);
            return RankDescriptionWriter.FALLBACK_DESCRIPTION;
        };

        mockMvc.perform(post("/admin/insects/orders/not-an-order/redescribe"))
                .andExpect(redirectedUrl("/insects/orders"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));
        mockMvc.perform(post("/admin/insects/families/not-a-family/redescribe"))
                .andExpect(redirectedUrl("/insects/families"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));
        mockMvc.perform(post("/admin/insects/genera/not-a-genus/redescribe"))
                .andExpect(redirectedUrl("/insects/genera"))
                .andExpect(flash().attribute("redescribeNotice", NOT_FOUND));

        assertThat(asked).isEmpty();
    }

    @Test
    void redescribe_aRankWithRealText_isAnsweredNotAPlaceholderWithoutCallingTheCommand() throws Exception {
        List<InsectRankName> asked = new ArrayList<>();
        InsectsControllerTestConfig.redescribe = rank -> {
            asked.add(rank);
            return RankDescriptionWriter.FALLBACK_DESCRIPTION;
        };

        mockMvc.perform(post("/admin/insects/families/papilionidae/redescribe"))
                .andExpect(redirectedUrl("/insects/families/papilionidae"))
                .andExpect(flash().attribute("redescribeNotice", REFUSED));

        assertThat(asked).isEmpty();
    }
}
