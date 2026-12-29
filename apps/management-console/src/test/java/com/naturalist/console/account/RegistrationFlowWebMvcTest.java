package com.naturalist.console.account;

import com.naturalist.account.AccessLevel;
import com.naturalist.account.Account;
import com.naturalist.account.AccountQuery;
import com.naturalist.ddd.NamedValues;
import com.naturalist.naturalist.Naturalist;
import com.naturalist.notification.EmailSender;
import com.naturalist.notification.EmailSenderMock;
import com.naturalist.naturalist.NaturalistQuery;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

/**
 * Full-stack ({@code @SpringBootTest}, real security filter chain) coverage of public
 * self-registration and email verification. Runs on the mock-data profile like the other
 * console {@code @SpringBootTest}s; outbound mail is captured by a recording
 * {@link EmailSender} so the verification token can be read back exactly as a real user
 * would receive it.
 */
@SpringBootTest
class RegistrationFlowWebMvcTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static final Pattern TOKEN_IN_LINK = Pattern.compile("/verify\\?token=(\\S+)");

    @TestConfiguration
    static class RecordingEmailConfig {
        @Bean
        @Primary
        EmailSenderMock recordingEmailSender() {
            return new EmailSenderMock();
        }
    }

    @Autowired
    WebApplicationContext context;
    @Autowired
    EmailSenderMock emailSender;
    @Autowired
    AccountQuery accountQuery;
    @Autowired
    NaturalistQuery naturalistQuery;

    /** Each test is a different person signing up, so each arrives from its own address — one
     *  shared address would put the whole suite over the per-client {@code auth.register.client}
     *  ceiling (that ceiling is {@code RegistrationClientRateLimitWebMvcTest}'s subject). */
    private static final java.util.concurrent.atomic.AtomicInteger NEXT_CLIENT =
            new java.util.concurrent.atomic.AtomicInteger(1);

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        String client = "198.51.100." + NEXT_CLIENT.getAndIncrement();
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity())
                .defaultRequest(get("/").with(request -> {
                    request.setRemoteAddr(client);
                    return request;
                }))
                .build();
        emailSender.reset();
    }

    @Test
    void register_createsAccountAndNaturalist_autoLogsIn_andEmailsLink() throws Exception {
        String email = "ada@example.com";

        mockMvc.perform(post("/register").with(csrf())
                .param("email", email)
                .param("password", "correct horse battery")
                .param("publicHandle", "ada-lovelace")
                .param("givenName", "Ada")
                .param("familyName", "Lovelace"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/register?registered"))
                .andExpect(authenticated().withUsername(email));

        // Both domain records exist and are linked, without VISION yet (unverified).
        Account account = accountQuery.getByEmail(email).orElseThrow();
        assertThat(account.access()).isEqualTo(AccessLevel.BROWSE_ONLY);
        Naturalist naturalist = naturalistQuery.byAccount(account.name()).orElseThrow();
        assertThat(naturalist.publicHandle()).isEqualTo("ada-lovelace");
        assertThat(naturalist.givenName()).isEqualTo("Ada");

        // The verification link was emailed — from the configured public origin, not the
        // request's Host (MockMvc's is localhost): a forged Host must never reach the inbox.
        assertThat(emailSender.messages()).hasSize(1);
        assertThat(NamedValues.value(emailSender.messages().getFirst().to())).isEqualTo(email);
        assertThat(emailSender.messages().getFirst().body()).contains("http://naturalist.test/verify?token=");
    }

    /** Log-only has no site key, and a widget with none would only raise an error in the browser. */
    @Test
    void theForm_rendersNoWidget_whenThereIsNoSiteKey() throws Exception {
        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("cf-turnstile"))))
                .andExpect(content().string(not(containsString("challenges.cloudflare.com"))));
    }

    @Test
    void register_thenVerify_grantsVisionAndKeepsSessionAuthenticated() throws Exception {
        String email = "grace@example.com";

        MockHttpSession session = (MockHttpSession) mockMvc.perform(post("/register").with(csrf())
                .param("email", email)
                .param("password", "another good passphrase")
                .param("publicHandle", "grace-hopper")
                .param("givenName", "Grace"))
                .andExpect(redirectedUrl("/register?registered"))
                .andReturn().getRequest().getSession();

        String token = extractToken(emailSender.messages().getFirst().body());

        // Following the link (a GET, as a mail scanner would) shows the confirm page and
        // redeems NOTHING — the single-use token survives the prefetch.
        mockMvc.perform(get("/verify").param("token", token).session(session))
                .andExpect(status().isOk())
                .andExpect(model().attribute("confirm", true))
                .andExpect(model().attribute("token", token));
        assertThat(accountQuery.getByEmail(email).orElseThrow().access())
                .isEqualTo(AccessLevel.BROWSE_ONLY);

        // The user's confirm (CSRF-protected POST) in the same session redeems it:
        // self-serve policy grants VISION and the session stays authenticated.
        mockMvc.perform(post("/verify").with(csrf()).param("token", token).session(session))
                .andExpect(status().isOk())
                .andExpect(model().attribute("success", true))
                .andExpect(authenticated().withUsername(email));

        assertThat(accountQuery.getByEmail(email).orElseThrow().access())
                .isEqualTo(AccessLevel.VISION);
    }

    @Test
    void register_duplicateEmail_reRendersFormWithError_notAuthenticated() throws Exception {
        String email = "dup@example.com";
        mockMvc.perform(post("/register").with(csrf())
                .param("email", email).param("password", "first passphrase here")
                .param("publicHandle", "first-handle").param("givenName", "First"))
                .andExpect(redirectedUrl("/register?registered"));
        emailSender.reset();

        mockMvc.perform(post("/register").with(csrf())
                .param("email", email).param("password", "second passphrase here")
                .param("publicHandle", "second-handle").param("givenName", "Second"))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("error"))
                .andExpect(unauthenticated());

        assertThat(emailSender.messages()).isEmpty();

        assertThat(counts.violations("RegistrationController.submit.emailAvailable")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void register_shortPassword_reRendersFormWithError() throws Exception {
        mockMvc.perform(post("/register").with(csrf())
                .param("email", "short@example.com").param("password", "tiny")
                .param("publicHandle", "short-pw").param("givenName", "Shorty"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("error", containsString("8 characters")))
                .andExpect(unauthenticated());

        assertThat(accountQuery.getByEmail("short@example.com")).isEmpty();
        assertThat(emailSender.messages()).isEmpty();
    }

    @Test
    void register_overlongPassword_reRendersFormWithError_not500() throws Exception {
        // BCrypt rejects > 72 bytes with an IllegalArgumentException; the transaction must
        // observe the ceiling and refuse first, so the user sees the form, not an error page.
        mockMvc.perform(post("/register").with(csrf())
                .param("email", "long@example.com").param("password", "x".repeat(80))
                .param("publicHandle", "long-pw").param("givenName", "Longy"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("error", containsString("72")))
                .andExpect(unauthenticated());

        assertThat(accountQuery.getByEmail("long@example.com")).isEmpty();
        assertThat(emailSender.messages()).isEmpty();
    }

    @Test
    void register_mixedCaseEmail_isStoredCanonicallyAndLogsInEitherWay() throws Exception {
        mockMvc.perform(post("/register").with(csrf())
                .param("email", "  Mixed.Case@Example.COM ").param("password", "a fine passphrase")
                .param("publicHandle", "mixed-case").param("givenName", "Mixed"))
                .andExpect(redirectedUrl("/register?registered"))
                .andExpect(authenticated().withUsername("mixed.case@example.com"));

        assertThat(accountQuery.getByEmail("mixed.case@example.com")).isPresent();
        assertThat(NamedValues.value(emailSender.messages().getFirst().to())).isEqualTo("mixed.case@example.com");
    }

    @Test
    void register_malformedEmail_reRendersFormWithError() throws Exception {
        mockMvc.perform(post("/register").with(csrf())
                .param("email", "not-an-email").param("password", "a valid passphrase")
                .param("publicHandle", "bad-email").param("givenName", "Nomail"))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("error"))
                .andExpect(unauthenticated());
    }

    @Test
    void verify_badToken_showsFailurePageOnConfirm() throws Exception {
        // The GET cannot know the token is bad (it does not consult it); the POST does.
        mockMvc.perform(get("/verify").param("token", "not-a-real-token"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("confirm", true));
        mockMvc.perform(post("/verify").with(csrf()).param("token", "not-a-real-token"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("confirm", false))
                .andExpect(model().attribute("success", false));

        assertThat(counts.violations("RegistrationController.verify.tokenUsable")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }

    @Test
    void verify_missingToken_showsFailurePageWithoutConfirm() throws Exception {
        mockMvc.perform(get("/verify"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("confirm", false))
                .andExpect(model().attribute("success", false));
    }

    private static String extractToken(String emailBody) {
        Matcher matcher = TOKEN_IN_LINK.matcher(emailBody);
        assertThat(matcher.find()).as("verification link in email body").isTrue();
        return matcher.group(1);
    }

    @Test
    void register_aLastNameTooLongToStore_saysSoAndCreatesNothing() throws Exception {
        mockMvc.perform(post("/register").with(csrf())
                .param("email", "long@example.com")
                .param("password", "correct horse battery")
                .param("publicHandle", "long-name")
                .param("givenName", "Ada")
                .param("familyName", "x".repeat(Naturalist.MAX_FAMILY_NAME_LENGTH + 1)))
                .andExpect(content().string(containsString("a last name of at most 100 characters")));

        assertThat(accountQuery.getByEmail("long@example.com")).isEmpty();
        assertThat(counts.violations("RegistrationController.submit.familyName")).hasSize(1);
    }

    @Test
    void verify_blankToken_isCountedAsBlank_andShowsTheSameFailure() throws Exception {
        mockMvc.perform(post("/verify").with(csrf()).param("token", " "))
                .andExpect(status().isOk())
                .andExpect(model().attribute("success", false))
                .andExpect(model().attribute("message",
                        "This verification link is invalid or has expired. Request a fresh one from your profile."));

        assertThat(counts.violations("RegistrationController.verify.token")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
        assertThat(counts.violations("RegistrationController.verify.tokenUsable")).isEmpty();
    }
}
