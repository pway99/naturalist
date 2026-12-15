package com.naturalist.console.auth;

import com.naturalist.observation.OrganismObservation;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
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
 * The app security config protects domain routes, using insects pages as a
 * representative example: an anonymous request is bounced to login, and a
 * state-changing POST without a CSRF token is forbidden. App-level (full
 * {@code @SpringBootTest} with the real security filter chain) because it asserts
 * {@code SecurityConfiguration} behavior, not {@code InsectsController} rendering —
 * which lives in {@code insects-console}'s {@code InsectsCatalogWebMvcTest} slice.
 */
@SpringBootTest
class InsectsRouteSecurityWebMvcTest {

    /** Minimal valid JPEG: FF D8 FF E0 header + padding. */
    private static final byte[] TINY_JPEG = {
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0
    };

    @Autowired
    WebApplicationContext context;
    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void catalogListing_anonymous_isPermitted() throws Exception {
        // Anonymous browsing of the public catalog (the inversion): a rendered
        // rank-listing page returns 200 rather than being bounced to login.
        // (GET /insects itself only redirects to /insects/orders, so it cannot
        // distinguish "permitted" from "login bounce" — this asserts the target.)
        mockMvc.perform(get("/insects/orders"))
                .andExpect(status().isOk());
    }

    @Test
    void anyPage_anonymous_menuBarLinksIdentify() throws Exception {
        // The menu bar is the way in to /identify: every page links it, signed in or not.
        mockMvc.perform(get("/insects/orders"))
                .andExpect(status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("<a href=\"/identify\">Identify</a>")));
    }

    @Test
    void identify_anonymous_redirectsToLogin() throws Exception {
        MockMultipartFile file = new MockMultipartFile("image", "test.jpg", "image/jpeg", TINY_JPEG);
        mockMvc.perform(multipart("/insects/identify").file(file).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(result ->
                        assertThat(result.getResponse().getRedirectedUrl()).contains("/login"));
    }

    @Test
    void identify_authenticatedWithoutVision_isForbidden() throws Exception {
        MockMultipartFile file = new MockMultipartFile("image", "test.jpg", "image/jpeg", TINY_JPEG);
        mockMvc.perform(multipart("/insects/identify").file(file).with(csrf())
                .with(user("naturalist")
                        .authorities(new SimpleGrantedAuthority("ROLE_NATURALIST"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void identify_authenticatedWithVision_passesSecurityGate() throws Exception {
        MockMultipartFile file = new MockMultipartFile("image", "test.jpg", "image/jpeg", TINY_JPEG);
        mockMvc.perform(multipart("/insects/identify").file(file).with(csrf())
                .with(user("naturalist").authorities(
                        new SimpleGrantedAuthority("ROLE_NATURALIST"),
                        new SimpleGrantedAuthority("VISION"))))
                // VISION clears the authorization gate; the controller sends the cached form on to the
                // shared page as a 307, so the browser posts the same body again.
                .andExpect(status().isTemporaryRedirect())
                .andExpect(MockMvcResultMatchers.redirectedUrl("/identify"));
    }

    @Test
    void addImage_anonymous_redirectsToLogin() throws Exception {
        MockMultipartFile file = new MockMultipartFile("image", "test.jpg", "image/jpeg", TINY_JPEG);
        mockMvc.perform(multipart("/insects/battus-philenor/images").file(file).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(result ->
                        assertThat(result.getResponse().getRedirectedUrl()).contains("/login"));
    }

    @Test
    void addImage_missingCsrf_isForbidden() throws Exception {
        MockMultipartFile file = new MockMultipartFile("image", "test.jpg", "image/jpeg", TINY_JPEG);
        mockMvc.perform(multipart("/insects/battus-philenor/images").file(file)
                .with(user("naturalist").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void memberWrites_signedInButUnverified_areForbidden() throws Exception {
        // Launch 1.5: a never-verified registration may own no content, so it can be purged whole.
        SimpleGrantedAuthority naturalist = new SimpleGrantedAuthority("ROLE_NATURALIST");
        MockMultipartFile file = new MockMultipartFile("image", "test.jpg", "image/jpeg", TINY_JPEG);
        mockMvc.perform(post("/insects/battus-philenor/observe").with(csrf())
                .with(user("naturalist").authorities(naturalist)))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart("/insects/battus-philenor/images").file(file).with(csrf())
                .with(user("naturalist").authorities(naturalist)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/insects/battus-philenor/notes").param("notes", "x").with(csrf())
                .with(user("naturalist").authorities(naturalist)))
                .andExpect(status().isForbidden());
    }

    @Test
    void observe_signedInAndVerified_passesSecurityGate() throws Exception {
        mockMvc.perform(post("/insects/battus-philenor/observe").with(csrf())
                .with(user("naturalist").authorities(
                        new SimpleGrantedAuthority("ROLE_NATURALIST"),
                        new SimpleGrantedAuthority(NaturalistPrincipal.VERIFIED))))
                // VERIFIED clears the gate; the controller redirects a plain test user (no NaturalistPrincipal).
                .andExpect(status().is3xxRedirection());
    }

    /** The old insects identify page is public, as it was, and sends every visitor to the shared page. */
    @Test
    void insectsIdentify_redirectsToIdentify() throws Exception {
        mockMvc.perform(get("/insects/identify"))
                .andExpect(MockMvcResultMatchers.redirectedUrl("/identify"));
    }

    /**
     * The shared identify page is public, as {@code GET /insects/identify} was: identifying needs VISION, reading the
     * page does not.
     */
    @Test
    void getIdentify_anonymous_rendersThePage() throws Exception {
        mockMvc.perform(get("/identify"))
                .andExpect(status().isOk())
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("name=\"target\"")))
                // the app's header interceptor publishes the CSRF token the page's form posts back
                .andExpect(MockMvcResultMatchers.content().string(Matchers.containsString("name=\"_csrf\"")));
    }

    /** The page's example photos load for a visitor who is not signed in. */
    @Test
    void identifyExampleImage_anonymous_isServed() throws Exception {
        mockMvc.perform(get("/identification/examples/works-skipper.jpg"))
                .andExpect(status().isOk());
    }

    @Test
    void postIdentify_anonymous_redirectsToLogin() throws Exception {
        MockMultipartFile file = new MockMultipartFile("image", "test.jpg", "image/jpeg", TINY_JPEG);
        mockMvc.perform(multipart("/identify").file(file).param("target", "the insect").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(result ->
                        assertThat(result.getResponse().getRedirectedUrl()).contains("/login"));
    }

    @Test
    void postIdentify_withoutVision_denied() throws Exception {
        MockMultipartFile file = new MockMultipartFile("image", "test.jpg", "image/jpeg", TINY_JPEG);
        mockMvc.perform(multipart("/identify").file(file).param("target", "the insect").with(csrf())
                .with(user("naturalist").authorities(
                        new SimpleGrantedAuthority("ROLE_NATURALIST"),
                        new SimpleGrantedAuthority(NaturalistPrincipal.VERIFIED))))
                .andExpect(status().isForbidden());
    }

    @Test
    void postIdentify_withVision_passesSecurityGate() throws Exception {
        MockMultipartFile file = new MockMultipartFile("image", "test.jpg", "image/jpeg", TINY_JPEG);
        mockMvc.perform(multipart("/identify").file(file).param("target", "the insect").with(csrf())
                .with(user("naturalist").authorities(
                        new SimpleGrantedAuthority("ROLE_NATURALIST"),
                        new SimpleGrantedAuthority("VISION"))))
                // VISION clears the gate; the controller redirects a plain test user (no NaturalistPrincipal).
                .andExpect(status().isFound())
                .andExpect(MockMvcResultMatchers.redirectedUrl("/identify"));
    }

    /**
     * The species upload form shares image-upload.js with the identify page, which now renders a response that is not a
     * redirect. The species form's answers are still redirects, which the script follows as before: here a note over
     * the limit, refused before the photo is read, so nothing is stored.
     */
    @Test
    void addImage_speciesUploadForm_stillAnswersWithARedirect() throws Exception {
        MockMultipartFile file = new MockMultipartFile("image", "test.jpg", "image/jpeg", TINY_JPEG);
        mockMvc.perform(multipart("/insects/battus-philenor/images").file(file)
                .param("notes", "x".repeat(OrganismObservation.MAX_NOTES_LENGTH + 1)).with(csrf())
                .with(user("naturalist").authorities(
                        new SimpleGrantedAuthority("ROLE_NATURALIST"),
                        new SimpleGrantedAuthority(NaturalistPrincipal.VERIFIED))))
                .andExpect(status().isFound())
                .andExpect(MockMvcResultMatchers.redirectedUrl("/insects/battus-philenor?error=notes"));
    }
}
