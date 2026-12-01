package com.naturalist.console.account;

import com.naturalist.account.AccountCommand;
import com.naturalist.account.AccountName;
import com.naturalist.account.AccountQuery;
import com.naturalist.account.EmailVerificationTokenTestEntitySource;
import com.naturalist.account.TokenPurpose;
import com.naturalist.challenge.ChallengeSubmission;
import com.naturalist.challenge.ChallengeVerdict;
import com.naturalist.challenge.ChallengeVerifier;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.notification.EmailMessage;
import com.naturalist.notification.EmailSender;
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

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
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
        ScriptedVerifier scriptedResetVerifier() {
            return new ScriptedVerifier();
        }

        @Bean
        @Primary
        RecordingEmailSender recordingResetChallengeEmailSender() {
            return new RecordingEmailSender();
        }
    }

    static final class ScriptedVerifier implements ChallengeVerifier {
        final List<ChallengeSubmission> submissions = new CopyOnWriteArrayList<>();
        volatile ChallengeVerdict verdict = ChallengeVerdict.passed();

        @Override
        public ChallengeVerdict verify(ChallengeSubmission submission) {
            submissions.add(submission);
            return verdict;
        }
    }

    static final class RecordingEmailSender implements EmailSender {
        final List<EmailMessage> sent = new CopyOnWriteArrayList<>();

        @Override
        public boolean send(EmailMessage message) {
            sent.add(message);
            return true;
        }
    }

    @Autowired
    ScriptedVerifier verifier;
    @Autowired
    RecordingEmailSender emailSender;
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
        verifier.submissions.clear();
        verifier.verdict = ChallengeVerdict.passed();
        emailSender.sent.clear();
    }

    @Test
    void failed_reRenders_noTokenMinted_noMail() throws Exception {
        String email = account();
        verifier.verdict = ChallengeVerdict.failed("invalid-input-response");

        requestReset(email)
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Please complete the verification and try again.")))
                .andExpect(content().string(containsString("data-sitekey=\"a-site-key\"")));

        assertThat(verifier.submissions).singleElement()
                .satisfies(submission -> assertThat(submission.action()).isEqualTo("reset"));
        assertThat(resetTokens(email)).isZero();
        assertThat(emailSender.sent).isEmpty();
    }

    @Test
    void unavailable_failsClosed_with503AndRetryAfter_noTokenMinted_noMail() throws Exception {
        String email = account();
        verifier.verdict = ChallengeVerdict.unavailable("timeout");

        requestReset(email)
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "30"))
                .andExpect(content().string(containsString(
                        "We couldn't confirm your browser just now — please try again in a moment.")));

        assertThat(resetTokens(email)).isZero();
        assertThat(emailSender.sent).isEmpty();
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
