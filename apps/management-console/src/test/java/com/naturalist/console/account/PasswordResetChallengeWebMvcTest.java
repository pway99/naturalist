package com.naturalist.console.account;

import com.naturalist.account.AccountCommand;
import com.naturalist.account.AccountName;
import com.naturalist.account.AccountQuery;
import com.naturalist.account.EmailVerificationTokenTestEntitySource;
import com.naturalist.account.TokenPurpose;
import com.naturalist.challenge.ChallengeVerdict;
import com.naturalist.challenge.ChallengeVerifier;
import com.naturalist.challenge.ChallengeVerifierMock;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.notification.EmailSenderMock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.crypto.password.PasswordEncoder;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The reset request through the real filter chain with a scripted {@link ChallengeVerifier}: a
 * failed or unavailable challenge mints no token and sends no mail (ADR-027 D6, D7).
 */
@SpringBootTest(properties = "naturalist.challenge.site-key=a-site-key")
class PasswordResetChallengeWebMvcTest {

    private static final AtomicInteger COUNTER = new AtomicInteger();

    @TestConfiguration
    static class ScriptedChallenge {
        @Bean
        @Primary
        ChallengeVerifierMock scriptedResetVerifier() {
            return new ChallengeVerifierMock();
        }

        @Bean
        @Primary
        EmailSenderMock recordingResetChallengeEmailSender() {
            return new EmailSenderMock();
        }
    }

    @Autowired
    ChallengeVerifierMock verifier;
    @Autowired
    EmailSenderMock emailSender;
    @Autowired
    AccountCommand accountCommand;
    @Autowired
    AccountQuery accountQuery;
    @Autowired
    PasswordEncoder passwordEncoder;
    @Autowired
    NaturalistDatabase database;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context) {
        String client = "192.0.2." + COUNTER.incrementAndGet();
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
    void failed_reRenders_noTokenMinted_noMail() throws Exception {
        String email = account();
        verifier.answer(ChallengeVerdict.failed("invalid-input-response"));

        requestReset(email)
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Please complete the verification and try again.")))
                .andExpect(content().string(containsString("data-sitekey=\"a-site-key\"")));

        assertThat(verifier.submissions()).singleElement()
                .satisfies(submission -> assertThat(submission.action()).isEqualTo("reset"));
        assertThat(resetTokens(email)).isZero();
        assertThat(emailSender.messages()).isEmpty();
    }

    @Test
    void unavailable_failsClosed_with503AndRetryAfter_noTokenMinted_noMail() throws Exception {
        String email = account();
        verifier.answer(ChallengeVerdict.unavailable("timeout"));

        requestReset(email)
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "30"))
                .andExpect(content().string(containsString(
                        "We couldn't confirm your browser just now — please try again in a moment.")));

        assertThat(resetTokens(email)).isZero();
        assertThat(emailSender.messages()).isEmpty();
    }

    @Test
    void theRequestPage_rendersTheWidget_withTheResetAction() throws Exception {
        mockMvc.perform(get("/reset/request"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-sitekey=\"a-site-key\"")))
                .andExpect(content().string(containsString("data-action=\"reset\"")));
    }

    private String account() {
        String email = "reset-challenge-" + COUNTER.incrementAndGet() + "@example.org";
        accountCommand.register(email, passwordEncoder.encode("old password 1"));
        return email;
    }

    private long resetTokens(String email) {
        AccountName account = accountQuery.getByEmail(email).orElseThrow().name();
        return database.getNamed(EmailVerificationTokenTestEntitySource.class).entityStream()
                .filter(token -> token.account().equals(account))
                .filter(token -> token.purpose() == TokenPurpose.RESET_PASSWORD)
                .count();
    }

    private ResultActions requestReset(String email) throws Exception {
        return mockMvc.perform(post("/reset/request").with(csrf())
                .param("email", email)
                .param("cf-turnstile-response", "a-token"));
    }
}
