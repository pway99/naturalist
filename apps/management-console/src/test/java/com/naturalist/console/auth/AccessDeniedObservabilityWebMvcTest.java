package com.naturalist.console.auth;

import com.naturalist.ddd.NamedValues;
import com.naturalist.test.observability.ObserverCounts;
import com.naturalist.zone.ZoneQuery;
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
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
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
    private static final String MOVE_PHOTO = "/rank-photos/019b2a00-0003-7000-8000-000000000003/move"
            + "?domain=insects&rank=SPECIES&name=battus-philenor";

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Autowired
    WebApplicationContext context;
    @Autowired
    ZoneQuery zoneQuery;
    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void memberWrite_unverified_isCountedAsEmailVerified() throws Exception {
        mockMvc.perform(post("/insects/battus-philenor/notes").param("notes", "x").with(csrf())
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
        mockMvc.perform(post("/insects/battus-philenor/notes").param("notes", "x")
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

    @Test
    void zoneWrite_unverified_is403_andAddsNoZone() throws Exception {
        mockMvc.perform(post("/zones/new").with(csrf()).param("name", "Unverified Meadow").param("type", "BORDER")
                .with(user("naturalist").authorities(NATURALIST)))
                .andExpect(status().isForbidden());

        assertThat(counts.violations("ObservedAccessDeniedHandler.handle.emailVerified")).hasSize(1);
        assertThat(zoneQuery.info().all().stream()
                .anyMatch(info -> "Unverified Meadow".equals(NamedValues.value(info.name())))).isFalse();
    }

    /**
     * The admin login has no {@code VERIFIED}, and still reaches the page: with nothing chosen it asks for the
     * organism. The photo is insect-images.json's catalogue photo of the pipevine swallowtail, so nothing is moved.
     */
    @Test
    void movePhoto_adminAllowed() throws Exception {
        mockMvc.perform(post(MOVE_PHOTO).with(csrf())
                .with(user("admin").authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Choose an organism or give its EOL page, not both.")));

        assertThat(counts.violationsUnder("ObservedAccessDeniedHandler.handle")).isEmpty();
    }

    @Test
    void movePhoto_unverified_is403_countedAsEmailVerified() throws Exception {
        mockMvc.perform(post(MOVE_PHOTO).with(csrf())
                .with(user("naturalist").authorities(NATURALIST)))
                .andExpect(status().isForbidden());

        assertThat(counts.violations("ObservedAccessDeniedHandler.handle.emailVerified")).hasSize(1);
        assertThat(counts.violations("ObservedAccessDeniedHandler.handle.routeRuleKnown")).isEmpty();
    }

    /** A verified naturalist passes the rule; the photo names nobody who added it, so the page answers not found. */
    @Test
    void movePhoto_verified_reachesThePage() throws Exception {
        mockMvc.perform(post(MOVE_PHOTO).with(csrf())
                .with(user("naturalist").authorities(NATURALIST,
                        new SimpleGrantedAuthority(NaturalistPrincipal.VERIFIED))))
                .andExpect(status().isNotFound());

        assertThat(counts.violationsUnder("ObservedAccessDeniedHandler.handle")).isEmpty();
    }

    @Test
    void movePhoto_withoutCsrfToken_is403_evenForAnAdmin() throws Exception {
        mockMvc.perform(post(MOVE_PHOTO)
                .with(user("admin").authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isForbidden());

        assertThat(counts.violations("ObservedAccessDeniedHandler.handle.csrfTokenValid")).hasSize(1);
    }

    @Test
    void movePhotoPage_anonymous_redirectsToLogin() throws Exception {
        mockMvc.perform(get(MOVE_PHOTO))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void zonesPage_anonymous_redirectsToLogin() throws Exception {
        mockMvc.perform(get("/zones"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }
}
