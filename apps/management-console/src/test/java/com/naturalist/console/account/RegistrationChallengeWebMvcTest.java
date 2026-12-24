package com.naturalist.console.account;

import com.naturalist.account.AccountQuery;
import com.naturalist.challenge.ChallengeSubmission;
import com.naturalist.challenge.ChallengeVerdict;
import com.naturalist.challenge.ChallengeVerifier;
import com.naturalist.challenge.ChallengeVerifierMock;
import com.naturalist.notification.EmailSenderMock;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Registration through the real filter chain with a scripted {@link ChallengeVerifier}: only a
 * {@code PASSED} verdict creates an account or sends mail, and an unavailable service fails closed
 * (ADR-027 D6, D7).
 */
@SpringBootTest(properties = "naturalist.challenge.site-key=a-site-key")
class RegistrationChallengeWebMvcTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static final AtomicInteger NEXT_CLIENT = new AtomicInteger(1);

    @TestConfiguration
    static class ScriptedChallenge {
        @Bean
        @Primary
        ChallengeVerifierMock scriptedVerifier() {
            return new ChallengeVerifierMock();
        }

        @Bean
        @Primary
        EmailSenderMock recordingChallengeEmailSender() {
            return new EmailSenderMock();
        }
    }

    @Autowired
    ChallengeVerifierMock verifier;
    @Autowired
    EmailSenderMock emailSender;
    @Autowired
    AccountQuery accountQuery;

    private MockMvc mockMvc;
    private String client;

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context) {
        client = "198.51.100." + NEXT_CLIENT.getAndIncrement();
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity())
                .defaultRequest(get("/").with(request -> {
                    request.setRemoteAddr(client);
                    return request;
                }))
                .build();
        verifier.reset();
        emailSender.reset();
    }

    @Test
    void passed_registers_andTheVerifierSeesTheTokenActionAndAddress() throws Exception {
        register("passed@example.com", "passed-handle", "a-token")
                .andExpect(redirectedUrl("/register?registered"));

        assertThat(accountQuery.getByEmail("passed@example.com")).isPresent();
        assertThat(emailSender.messages()).hasSize(1);
        assertThat(verifier.submissions()).singleElement().satisfies(submission -> {
            assertThat(submission.token()).isEqualTo("a-token");
            assertThat(submission.action()).isEqualTo("register");
            assertThat(submission.clientAddress()).isEqualTo(client);
        });
    }

    @Test
    void failed_reRendersWithTheMessage_noAccount_noMail() throws Exception {
        verifier.answer(ChallengeVerdict.failed("invalid-input-response"));

        register("failed@example.com", "failed-handle", "a-token")
                .andExpect(status().isOk())
                .andExpect(model().attribute("error", "Please complete the verification and try again."))
                .andExpect(model().attribute("email", "failed@example.com"));

        assertThat(accountQuery.getByEmail("failed@example.com")).isEmpty();
        assertThat(emailSender.messages()).isEmpty();
    }

    @Test
    void failed_withABadForm_countsTheFormButAnswersOnlyTheChallenge() throws Exception {
        verifier.answer(ChallengeVerdict.failed("invalid-input-response"));

        register("not-an-email", "bad-form-handle", "a-token")
                .andExpect(model().attribute("error", "Please complete the verification and try again."));

        assertThat(counts.violations("RegistrationController.submit.email")).hasSize(1);
    }

    @Test
    void passed_withABadForm_isRefusedHere_andNeverReachesTheTransaction() throws Exception {
        register("not-an-email", "bad-form-handle", "a-token")
                .andExpect(model().attribute("error", containsString("a valid email")));

        assertThat(counts.violations("RegistrationController.submit.email")).hasSize(1);
        assertThat(counts.violations("RegistrationTransaction.register.email")).isEmpty();
        assertThat(emailSender.messages()).isEmpty();
    }

    @Test
    void unavailable_failsClosed_with503AndRetryAfter_noAccount_noMail() throws Exception {
        verifier.answer(ChallengeVerdict.unavailable("timeout"));

        register("unavailable@example.com", "unavailable-handle", "a-token")
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "30"))
                .andExpect(model().attribute("error",
                        "We couldn't confirm your browser just now — please try again in a moment."));

        assertThat(accountQuery.getByEmail("unavailable@example.com")).isEmpty();
        assertThat(emailSender.messages()).isEmpty();
    }

    @Test
    void anOverlongToken_isAFailedChallenge_withoutReachingTheVerifier() throws Exception {
        String overlong = "x".repeat(ChallengeSubmission.MAX_TOKEN_LENGTH + 1);

        register("overlong@example.com", "overlong-handle", overlong)
                .andExpect(status().isOk())
                .andExpect(model().attribute("error", "Please complete the verification and try again."));

        assertThat(verifier.submissions()).isEmpty();
        assertThat(accountQuery.getByEmail("overlong@example.com")).isEmpty();
    }

    @Test
    void theLongestLegalToken_stillReachesTheVerifier() throws Exception {
        register("longest@example.com", "longest-handle", "x".repeat(ChallengeSubmission.MAX_TOKEN_LENGTH))
                .andExpect(redirectedUrl("/register?registered"));

        assertThat(verifier.submissions()).hasSize(1);
    }

    @Test
    void theForm_rendersTheWidget_withTheSiteKeyAndAction() throws Exception {
        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-sitekey=\"a-site-key\"")))
                .andExpect(content().string(containsString("data-action=\"register\"")))
                .andExpect(content().string(containsString("https://challenges.cloudflare.com/turnstile/v0/api.js")));
    }

    @Test
    void aReRenderedForm_stillCarriesTheWidget() throws Exception {
        verifier.answer(ChallengeVerdict.failed("timeout-or-duplicate"));

        register("rerender@example.com", "rerender-handle", "a-token")
                .andExpect(content().string(containsString("data-sitekey=\"a-site-key\"")));
    }

    private ResultActions register(String email, String handle, String token) throws Exception {
        return mockMvc.perform(post("/register").with(csrf())
                .param("email", email)
                .param("password", "correct horse battery")
                .param("publicHandle", handle)
                .param("givenName", "Ada")
                .param("cf-turnstile-response", token));
    }
}
