package com.naturalist.library.site;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.library.TestLibraryIdentifiers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The page's list, add and remove. That only an administrator reaches it is asserted app-side. */
@WebMvcTest
class ReferenceSitesControllerWebMvcTest {

    @RegisterExtension
    static final NaturalistTestExtension database = ReferenceSitesControllerTestConfig.DATABASE;

    private static final String EOL = NamedValues.value(TestLibraryIdentifiers.ReferenceSites.Eol).toString();

    @Autowired
    MockMvc mockMvc;

    @Test
    void list_showsEverySite_withItsRemoveForm() throws Exception {
        assertThat(page("/admin/reference-sites"))
                .contains("<td>eol.org</td>", "<td>inaturalist.org</td>", "<td>wikipedia.org</td>")
                .contains("action=\"/admin/reference-sites/" + EOL + "/remove\"")
                .doesNotContain("role=\"alert\"");
    }

    @Test
    void list_carriesTheCsrfTokenInEveryForm() throws Exception {
        String html = mockMvc.perform(get("/admin/reference-sites")
                .requestAttr("naturalistCsrfParam", "_csrf")
                .requestAttr("naturalistCsrfToken", "token-for-this-test"))
                .andReturn().getResponse().getContentAsString();
        String section = html.substring(html.indexOf("admin-reference-sites"));

        assertThat(section.split("token-for-this-test", -1)).as("three remove forms and the add form").hasSize(5);
    }

    @Test
    void add_listsTheSite_inLowerCase() throws Exception {
        mockMvc.perform(post("/admin/reference-sites").param("host", " BugGuide.net "))
                .andExpect(redirectedUrl("/admin/reference-sites"));

        assertThat(page("/admin/reference-sites")).contains("<td>bugguide.net</td>");
    }

    @Test
    void add_aMalformedHost_saysSo_andListsNothing() throws Exception {
        for (String host : new String[]{"", "https://bugguide.net", "bugguide.net/node", "localhost", "127.0.0.1", "<b>"}) {
            mockMvc.perform(post("/admin/reference-sites").param("host", host))
                    .andExpect(redirectedUrl("/admin/reference-sites?error=malformed"));
        }
        mockMvc.perform(post("/admin/reference-sites"))
                .andExpect(redirectedUrl("/admin/reference-sites?error=malformed"));

        assertThat(page("/admin/reference-sites?error=malformed"))
                .contains("role=\"alert\"", "Nothing was added")
                .doesNotContain("bugguide.net");
    }

    @Test
    void add_aSiteAlreadyListed_saysSo() throws Exception {
        mockMvc.perform(post("/admin/reference-sites").param("host", "EOL.org"))
                .andExpect(redirectedUrl("/admin/reference-sites?error=listed"));

        assertThat(page("/admin/reference-sites?error=listed")).contains("already on the list");
    }

    @Test
    void remove_takesTheSiteOffTheList_andRemovingItAgainChangesNothing() throws Exception {
        for (int time = 0; time < 2; time++) {
            mockMvc.perform(post("/admin/reference-sites/{id}/remove", EOL))
                    .andExpect(redirectedUrl("/admin/reference-sites"));
        }

        assertThat(page("/admin/reference-sites"))
                .contains("<td>inaturalist.org</td>")
                .doesNotContain("<td>eol.org</td>");
    }

    @Test
    void remove_anUnreadableId_redirectsInsteadOf500() throws Exception {
        mockMvc.perform(post("/admin/reference-sites/{id}/remove", "not-a-uuid"))
                .andExpect(redirectedUrl("/admin/reference-sites?error=not-removed"));
    }

    @Test
    void list_anUnknownErrorValue_isNotShown() throws Exception {
        assertThat(page("/admin/reference-sites?error=call-this-number"))
                .doesNotContain("call-this-number", "role=\"alert\"");
        assertThat(database.counts().violations("ReferenceSitesController.list.error")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    private String page(String url) throws Exception {
        return mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }
}
