package com.naturalist.console.auth;

import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Every 403 the security chain gives a signed-in caller is counted by {@link ObservedAccessDeniedHandler}
 * under the rule that refused it, and the response is still a 403. {@link ObserverCounts} isolates each
 * test's counts.
 */
@SpringBootTest
class AccessDeniedObservabilityWebMvcTest {

    private static final byte[] TINY_JPEG = {
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0
    };
    private static final SimpleGrantedAuthority NATURALIST = new SimpleGrantedAuthority("ROLE_NATURALIST");

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Autowired
    WebApplicationContext context;
    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void memberWrite_unverified_isCountedAsEmailVerified() throws Exception {
        mockMvc.perform(post("/insects/battus-philenor/observe").with(csrf())
                .with(user("naturalist").authorities(NATURALIST)))
                .andExpect(status().isForbidden());

        assertThat(counts.violations("ObservedAccessDeniedHandler.handle.emailVerified")).hasSize(1);
        assertThat(counts.violations("ObservedAccessDeniedHandler.handle.hasVision")).isEmpty();
    }

    @Test
    void insectsIdentify_withoutVision_isCountedAsHasVision() throws Exception {
        MockMultipartFile file = new MockMultipartFile("image", "test.jpg", "image/jpeg", TINY_JPEG);
        mockMvc.perform(multipart("/insects/identify").file(file).with(csrf())
                .with(user("naturalist").authorities(NATURALIST)))
                .andExpect(status().isForbidden());

        assertThat(counts.violations("ObservedAccessDeniedHandler.handle.hasVision")).hasSize(1);
    }

    @Test
    void postIdentify_withoutVision_isCountedAsHasVision() throws Exception {
        MockMultipartFile file = new MockMultipartFile("image", "test.jpg", "image/jpeg", TINY_JPEG);
        mockMvc.perform(multipart("/identify").file(file).param("target", "the insect").with(csrf())
                .with(user("naturalist").authorities(NATURALIST)))
                .andExpect(status().isForbidden());

        assertThat(counts.violations("ObservedAccessDeniedHandler.handle.hasVision")).hasSize(1);
        assertThat(counts.violations("ObservedAccessDeniedHandler.handle.routeRuleKnown")).isEmpty();
    }

    @Test
    void missingCsrfToken_isCountedAsCsrfTokenValid() throws Exception {
        mockMvc.perform(post("/insects/battus-philenor/observe")
                .with(user("naturalist").authorities(NATURALIST)))
                .andExpect(status().isForbidden());

        assertThat(counts.violations("ObservedAccessDeniedHandler.handle.csrfTokenValid")).hasSize(1);
        assertThat(counts.violations("ObservedAccessDeniedHandler.handle.emailVerified")).isEmpty();
    }

    @Test
    void adminPage_withoutAdminRole_isCountedAsHasAdminRole() throws Exception {
        mockMvc.perform(get("/admin/usage").with(user("naturalist").authorities(NATURALIST)))
                .andExpect(status().isForbidden());

        assertThat(counts.violations("ObservedAccessDeniedHandler.handle.hasAdminRole")).hasSize(1);
    }
}
