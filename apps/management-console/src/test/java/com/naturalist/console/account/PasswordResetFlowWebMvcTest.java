package com.naturalist.console.account;

import com.naturalist.account.AccountCommand;
import com.naturalist.account.AccountQuery;
import com.naturalist.ddd.EmailAddress;
import com.naturalist.ddd.NamedValues;
import com.naturalist.notification.EmailSenderMock;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Password reset through the real filter chain (launch 5.4): the request page answers the same
 * whether or not the email has an account, the emailed link is built from the configured public
 * origin, a GET of it redeems nothing, and a reset ends the sessions the old password opened.
 *
 * <p>Outbound mail is recorded; the mail executor runs the send inline by default so the link is
 * readable at once, and can be told to hold the send instead, to show it never runs on the
 * request thread. Each test arrives from its own address and spends at most three permits of the
 * per-client {@code auth.reset.client} ceiling (requests) and, except the test of that ceiling,
 * at most three of {@code auth.reset.redeem.client} (redeems).
 */
@SpringBootTest
class PasswordResetFlowWebMvcTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static final Pattern TOKEN_IN_LINK = Pattern.compile("/reset\\?token=(\\S+)");
    private static final AtomicInteger COUNTER = new AtomicInteger();
    private static final String SENT =
            "If that email has an account, we've sent a link to reset your password. It works for one hour.";
    private static final String INVALID = "This reset link is invalid or has expired.";
    private static final String OLD_PASSWORD = "old password 1";
    private static final String NEW_PASSWORD = "new password 1";

    @TestConfiguration
    static class RecordingConfig {
        @Bean
        @Primary
        EmailSenderMock recordingResetEmailSender() {
            return new EmailSenderMock();
        }

        @Bean
        @Primary
        @Qualifier("applicationTaskExecutor")
        HoldingTaskExecutor holdingTaskExecutor() {
            return new HoldingTaskExecutor();
        }
    }

    /** Runs each task inline; while {@link #hold} is set keeps it for the test to run, and while
     *  {@link #reject} is set refuses it as a shut-down or full executor would. */
    static final class HoldingTaskExecutor implements TaskExecutor {
        final List<Runnable> held = new CopyOnWriteArrayList<>();
        volatile boolean hold;
        volatile boolean reject;

        @Override
        public void execute(Runnable task) {
            if (reject) {
                throw new TaskRejectedException("executor is shutting down");
            }
            if (hold) {
                held.add(task);
            } else {
                task.run();
            }
        }
    }

    @Autowired
    WebApplicationContext context;
    @Autowired
    EmailSenderMock emailSender;
    @Autowired
    HoldingTaskExecutor executor;
    @Autowired
    RegistrationTransaction registration;
    @Autowired
    AccountCommand accountCommand;
    @Autowired
    AccountQuery accountQuery;
    @Autowired
    PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        String client = "198.18.0." + COUNTER.incrementAndGet();
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity())
                .defaultRequest(get("/").with(fromAddress(client)))
                .build();
        emailSender.reset();
        executor.held.clear();
        executor.hold = false;
        executor.reject = false;
    }

    @AfterEach
    void release() {
        executor.hold = false;
        executor.reject = false;
    }

    @Test
    void loginPage_offersResetLink_andAsksForEmail() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/reset/request\"")))
                .andExpect(content().string(containsString(">Email<")));
    }

    @Test
    void loginPage_showsPasswordChangedNotice() throws Exception {
        mockMvc.perform(get("/login").param("reset", "<script>"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Your password has been changed — please sign in.")))
                .andExpect(content().string(not(containsString("<script>"))));
    }

    @Test
    void request_knownAndUnknownEmail_renderTheSamePage() throws Exception {
        String known = accountOnly();

        String knownBody = requestReset(known);
        String unknownBody = requestReset(freshEmail());

        assertThat(knownBody).contains(SENT).isEqualTo(unknownBody);
        assertThat(emailSender.messages()).singleElement().satisfies(message -> {
            assertThat(NamedValues.value(message.to())).isEqualTo(known);
            assertThat(message.body()).contains("http://naturalist.test/reset?token=");
        });
    }

    @Test
    void request_sendsMailOffTheRequestThread() throws Exception {
        String email = accountOnly();
        executor.hold = true;

        requestReset(email);

        assertThat(emailSender.messages()).isEmpty();
        assertThat(executor.held).hasSize(1);
        executor.held.getFirst().run();
        assertThat(emailSender.messages()).singleElement()
                .satisfies(message -> assertThat(NamedValues.value(message.to())).isEqualTo(email));
    }

    @Test
    void request_malformedEmail_reRendersWithMessage() throws Exception {
        mockMvc.perform(post("/reset/request").with(csrf()).param("email", "not-an-email"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Please enter a valid email address.")))
                .andExpect(content().string(not(containsString(SENT))));
        assertThat(emailSender.messages()).isEmpty();
    }

    @Test
    void resetLink_GET_doesNotRedeem() throws Exception {
        String email = accountOnly();
        String token = emailedToken(email);

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(get("/reset").param("token", token))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("value=\"" + token + "\"")));
        }

        resetWith(token, NEW_PASSWORD, NEW_PASSWORD)
                .andExpect(redirectedUrl("/login?reset"));
    }

    @Test
    void reset_success_redirectsToLogin_andNewPasswordWorks() throws Exception {
        String email = loginable();
        String token = emailedToken(email);

        resetWith(token, NEW_PASSWORD, NEW_PASSWORD)
                .andExpect(redirectedUrl("/login?reset"));

        mockMvc.perform(formLogin().user(email).password(NEW_PASSWORD))
                .andExpect(authenticated().withUsername(email));
        mockMvc.perform(formLogin().user(email).password(OLD_PASSWORD))
                .andExpect(unauthenticated());
    }

    @Test
    void reset_endsSessionsSignedInWithTheOldPassword() throws Exception {
        String email = loginable();
        MockHttpSession oldSession = (MockHttpSession) mockMvc.perform(formLogin().user(email).password(OLD_PASSWORD))
                .andExpect(authenticated().withUsername(email))
                .andReturn().getRequest().getSession();
        String token = emailedToken(email);

        resetWith(token, NEW_PASSWORD, NEW_PASSWORD)
                .andExpect(redirectedUrl("/login?reset"));

        mockMvc.perform(get("/").session(oldSession))
                .andExpect(redirectedUrl("/login?expired"));
    }

    @Test
    void reset_badPassword_reRendersWithToken() throws Exception {
        String token = emailedToken(accountOnly());

        resetWith(token, "short", "short")
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"" + token + "\"")))
                .andExpect(content().string(containsString("Your new password needs at least 8 characters.")));
    }

    @Test
    void reset_mismatchedConfirmation_reRendersWithToken() throws Exception {
        String token = emailedToken(accountOnly());

        resetWith(token, NEW_PASSWORD, "other password 1")
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"" + token + "\"")))
                .andExpect(content().string(containsString("The two passwords must match.")));
    }

    @Test
    void request_executorRejects_stillRendersTheSamePage() throws Exception {
        String email = accountOnly();
        executor.reject = true;

        String body = requestReset(email);

        assertThat(body).contains(SENT);
        assertThat(emailSender.messages()).isEmpty();
    }

    @Test
    void reset_usedOrUnknownToken_showsInvalidLink() throws Exception {
        String token = emailedToken(accountOnly());
        resetWith(token, NEW_PASSWORD, NEW_PASSWORD)
                .andExpect(redirectedUrl("/login?reset"));

        resetWith(token, "newer password 1", "newer password 1")
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(INVALID)))
                .andExpect(content().string(containsString("href=\"/reset/request\"")));

        // Unknown token, from another address so this case starts from a fresh redeem budget.
        mockMvc.perform(post("/reset").with(csrf()).with(fromAddress("198.18.1." + COUNTER.incrementAndGet()))
                .param("token", "not-a-real-token")
                .param("password", NEW_PASSWORD)
                .param("confirmation", NEW_PASSWORD))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(INVALID)))
                .andExpect(content().string(containsString("href=\"/reset/request\"")));

        assertThat(counts.violations("PasswordResetController.reset.tokenUsable")).hasSize(2);
    }

    /** Refused at the edge: three blank-token posts spend none of this client's permits. */
    @Test
    void reset_blankToken_showsInvalidLink_withoutSpendingAPermit() throws Exception {
        for (int i = 0; i < 3; i++) {
            resetWith("", NEW_PASSWORD, NEW_PASSWORD)
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString(INVALID)))
                    .andExpect(content().string(containsString("href=\"/reset/request\"")));
        }

        assertThat(requestReset(accountOnly())).contains(SENT);
        assertThat(emailSender.messages()).hasSize(1);
    }

    /** Redeems have their own per-client ceiling: ten junk-token posts, and the eleventh is refused. */
    @Test
    void reset_overRedeemClientLimit_answers429() throws Exception {
        for (int i = 0; i < 10; i++) {
            resetWith("junk-token", NEW_PASSWORD, NEW_PASSWORD)
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString(INVALID)));
        }

        resetWith("junk-token", NEW_PASSWORD, NEW_PASSWORD)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "60"))
                .andExpect(content().string(containsString("Too many requests right now — please try again in a minute.")));

        assertThat(counts.violations("PasswordResetController.reset.withinRateLimit")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("warn"));
    }

    @Test
    void reset_suspendedAccount_showsInvalidLink() throws Exception {
        String email = accountOnly();
        String token = emailedToken(email);
        accountCommand.suspend(accountQuery.getByEmail(email).orElseThrow().name());

        resetWith(token, NEW_PASSWORD, NEW_PASSWORD)
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(INVALID)))
                .andExpect(content().string(containsString("href=\"/reset/request\"")));
    }

    @Test
    void anonymous_canReachBothPages() throws Exception {
        mockMvc.perform(get("/reset/request"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/reset").param("token", "x"))
                .andExpect(status().isOk());
    }

    private static RequestPostProcessor fromAddress(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }

    private static String freshEmail() {
        return "reset-flow-" + COUNTER.incrementAndGet() + "@example.org";
    }

    /** An account with no naturalist: enough to request and redeem a reset. */
    private String accountOnly() {
        String email = freshEmail();
        accountCommand.register(email, passwordEncoder.encode(OLD_PASSWORD));
        return email;
    }

    /** A registered naturalist who can sign in. */
    private String loginable() {
        String email = freshEmail();
        int n = COUNTER.incrementAndGet();
        registration.register("198.18.2." + n, EmailAddress.of(email), OLD_PASSWORD,
                "reset-flow-" + n, "Ada", null);
        return email;
    }

    private String requestReset(String email) throws Exception {
        return mockMvc.perform(post("/reset/request").with(csrf()).param("email", email))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private String emailedToken(String email) throws Exception {
        requestReset(email);
        assertThat(emailSender.messages()).isNotEmpty();
        Matcher matcher = TOKEN_IN_LINK.matcher(emailSender.messages().getLast().body());
        assertThat(matcher.find()).as("reset link in email body").isTrue();
        return matcher.group(1);
    }

    private ResultActions resetWith(String token, String password,
                                    String confirmation) throws Exception {
        return mockMvc.perform(post("/reset").with(csrf())
                .param("token", token)
                .param("password", password)
                .param("confirmation", confirmation));
    }
}
