package com.naturalist.console.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The header's Admin menu (published by {@link NaturalistHeaderInterceptor} as
 * {@code naturalistAdmin} and rendered by {@code layout/page.jte}) lists every {@code /admin}
 * view for an ADMIN, and is absent for a naturalist and an anonymous visitor. App-level, so
 * the real security chain, interceptor and layout all take part.
 */
@SpringBootTest
class AdminMenuWebMvcTest {

    private static final String[] ADMIN_LINKS = {
            "href=\"/admin/accounts\"",
            "href=\"/admin/usage\"",
            "href=\"/admin/catalog\"",
            "href=\"/admin/domain-services\"",
            "href=\"/admin/resilience\""
    };

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    void adminMenu_listsEveryAdminView_forAdmin() throws Exception {
        String home = home(get("/").with(user("naturalist").roles("ADMIN")));

        assertThat(home).contains("<summary>Admin ");
        assertThat(home).contains(ADMIN_LINKS);
    }

    @Test
    void adminMenu_absent_forNaturalist() throws Exception {
        String home = home(get("/").with(user("alice").roles("NATURALIST")));

        assertThat(home).doesNotContain("<summary>Admin ");
        assertThat(home).doesNotContain(ADMIN_LINKS);
    }

    @Test
    void adminMenu_absent_forAnonymous() throws Exception {
        String home = home(get("/"));

        assertThat(home).doesNotContain("<summary>Admin ");
        assertThat(home).doesNotContain(ADMIN_LINKS);
    }

    private String home(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }
}
