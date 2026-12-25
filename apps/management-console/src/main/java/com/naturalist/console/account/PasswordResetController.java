package com.naturalist.console.account;

import com.naturalist.account.InvalidTokenException;
import com.naturalist.challenge.ChallengeVerdict;
import com.naturalist.console.auth.AccountSessions;
import com.naturalist.console.auth.ClientKey;
import com.naturalist.console.challenge.ChallengeGate;
import com.naturalist.console.email.EmailProperties;
import com.naturalist.ddd.EmailAddress;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.notification.EmailMessage;
import com.naturalist.notification.EmailSender;
import com.naturalist.observability.Constraint;
import com.naturalist.observability.Handling;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.RateLimitExceededException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Password reset for a signed-out naturalist (launch 5.4). Both routes are {@code permitAll} in
 * {@link com.naturalist.console.SecurityConfiguration} ({@code /reset/**} matches {@code /reset}).
 *
 * <p><strong>Request</strong> answers with one page whether or not the email has an account, and
 * sends the mail on the application task executor, so neither the page nor its timing tells a
 * visitor which addresses are registered. The link is built from the configured public origin,
 * never from the request.
 *
 * <p><strong>Reset</strong> follows the verify pattern: a GET of the emailed link only shows the
 * form (a mail scanner's prefetch must not burn the single-use token) and the CSRF-protected POST
 * redeems it. A successful reset ends every live session of the account, so a session opened with
 * the old password does not outlive it, then sends the user to sign in.
 *
 * <p>Refusals the command raises are already counted there (its rate, argument and token
 * decisions); this edge answers them without counting them again (B1).
 */
@Controller
class PasswordResetController {

    /** The action the widget declares and the vendor echoes back (ADR-027 D6). */
    private static final String CHALLENGE_ACTION = "reset";

    static final String SENT_MESSAGE =
            "If that email has an account, we've sent a link to reset your password. It works for one hour.";
    static final String INVALID_LINK_MESSAGE = "This reset link is invalid or has expired.";
    private static final String TOO_MANY_MESSAGE = "Too many requests right now — please try again in a minute.";
    private static final String INVALID_EMAIL_MESSAGE = "Please enter a valid email address.";
    private static final String PASSWORD_RULES_MESSAGE = "Please choose a new password of at least "
            + RegistrationTransaction.MIN_PASSWORD_LENGTH + " characters and type it twice.";

    /** ALWAYS: password reset is an attack surface; the valid rows are the baseline a burst of bare links stands out against. */
    private static final Observer observer =
            Observer.forClass(PasswordResetController.class, Observer.MonitoringMode.ALWAYS);

    private final PasswordResetCommand passwordReset;
    private final ChallengeGate challenge;
    private final EmailSender emailSender;
    private final EmailProperties emailProperties;
    private final AccountSessions accountSessions;
    private final TaskExecutor mailExecutor;

    PasswordResetController(PasswordResetCommand passwordReset,
                            ChallengeGate challenge,
                            EmailSender emailSender,
                            EmailProperties emailProperties,
                            AccountSessions accountSessions,
                            @Qualifier("applicationTaskExecutor") TaskExecutor mailExecutor) {
        this.passwordReset = passwordReset;
        this.challenge = challenge;
        this.emailSender = emailSender;
        this.emailProperties = emailProperties;
        this.accountSessions = accountSessions;
        this.mailExecutor = mailExecutor;
    }

    @GetMapping("/reset/request")
    String requestForm(HttpServletRequest request, Model model) {
        return requestPage(model, request, false, "", null);
    }

    @PostMapping("/reset/request")
    String request(@RequestParam(value = "email", required = false) EmailAddress email,
                   HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("request");
        // counted first, answered after the challenge: an unverified browser learns nothing about the address it sent
        boolean emailRefused = methodObserver.arguments(i -> i.emailAddress(email, "email"))
                .observe(Level.INFO)
                .isNotValid();
        // Before the command and its rate limits (ADR-027 D7): a failed challenge spends none of
        // the budget honest requests share.
        ChallengeVerdict verdict = challenge.verify(request, CHALLENGE_ACTION);
        if (verdict.outcome() == ChallengeVerdict.Outcome.UNAVAILABLE) {
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            response.setHeader("Retry-After", "30");
            return requestPage(model, request, false,
                    "We couldn't confirm your browser just now — please try again in a moment.", email);
        }
        if (!verdict.isPassed()) {
            return requestPage(model, request, false, "Please complete the verification and try again.", email);
        }

        if (emailRefused) {
            return requestPage(model, request, false, INVALID_EMAIL_MESSAGE, email);
        }

        Optional<String> rawToken;
        try {
            rawToken = passwordReset.request(ClientKey.of(request), email);
        } catch (RateLimitExceededException tooMany) {
            methodObserver.refused("withinRateLimit").observe(Level.WARN);
            response.setStatus(429);
            response.setHeader("Retry-After", "60");
            return requestPage(model, request, false, TOO_MANY_MESSAGE, email);
        } catch (InvariantViolationException invalid) {
            // The edge already refused a malformed address, so this is a fault below the edge for
            // a known email, counted by the command. Answer as for any address: a different page
            // would tell which addresses have an account.
            methodObserver.noticeError("resetRequest", invalid, Handling.SWALLOWED);
            return requestPage(model, request, true, "", null);
        }

        rawToken.ifPresent(token -> {
            EmailMessage message = resetMessage(email, token);
            // Off the request thread: an inline send would make a known address answer slower
            // than an unknown one. Delivery is best-effort; the user can ask again.
            try {
                mailExecutor.execute(() -> sendReset(message));
            } catch (TaskRejectedException rejected) {
                // Only a known email reaches here, so a 500 would tell which addresses have an
                // account: count it and answer with the same page. The user can ask again.
                methodObserver.noticeError("taskSubmit", rejected, Handling.SWALLOWED);
            }
        });
        return requestPage(model, request, true, "", null);
    }

    /**
     * The emailed link lands here. A GET never redeems: mail scanners follow links before the
     * user does and would burn the single-use token. The {@link #reset POST} redeems it.
     */
    @GetMapping("/reset")
    String resetForm(@RequestParam(value = "token", required = false) String token,
                     HttpServletRequest request, Model model) {
        if (observer.arguments("resetForm", i -> i.notBlank(token, "token"))
                .observe(Level.INFO)
                .isNotValid()) {
            return invalidLink(model);
        }
        return resetPage(model, request, token, "");
    }

    @PostMapping("/reset")
    String reset(@RequestParam(value = "token", required = false) String token,
                 @RequestParam(value = "password", required = false) String password,
                 @RequestParam(value = "confirmation", required = false) String confirmation,
                 HttpServletRequest request, HttpServletResponse response, Model model) {
        InvariantObservation given = observer.arguments("reset", i -> i
                .notBlank(token, "token")
                .notBlank(password, "password")
                .whenNotNull(password, c -> c
                        .atLeast(password.length(), RegistrationTransaction.MIN_PASSWORD_LENGTH,
                                "password.length")
                        .atMost(password.getBytes(StandardCharsets.UTF_8).length,
                                RegistrationTransaction.MAX_PASSWORD_BYTES, "password.bytes")
                        .isTrue(password.equals(confirmation), "password.confirmation")))
                .observe(Level.INFO);
        if (given.isNotValid()) {
            if (refuses(given, "token")) {
                return invalidLink(model);
            }
            return resetPage(model, request, token, passwordNeeds(given));
        }

        String email;
        try {
            email = passwordReset.reset(ClientKey.of(request), token, password, confirmation);
        } catch (RateLimitExceededException tooMany) {
            observer.refused("reset", "withinRateLimit").observe(Level.WARN);
            response.setStatus(429);
            response.setHeader("Retry-After", "60");
            return resetPage(model, request, token, TOO_MANY_MESSAGE);
        } catch (InvariantViolationException invalid) {
            // The edge already checked the form, so this is a stored-state fault the command
            // counted; the link cannot be used, so answer as for one that is invalid.
            observer.noticeError("reset", "passwordReset", invalid, Handling.SWALLOWED);
            return invalidLink(model);
        } catch (InvalidTokenException invalidOrExpired) {
            observer.refused("reset", "tokenUsable").observe(Level.INFO);
            return invalidLink(model);
        }
        accountSessions.endAll(email);
        return "redirect:/login?reset";
    }

    /** Runs on the mail executor's thread, where nothing else would notice a failure. */
    private void sendReset(EmailMessage message) {
        try {
            emailSender.send(message);
        } catch (RuntimeException failed) {
            observer.noticeError("sendReset", "mailSend", failed, Handling.SWALLOWED);
        }
    }

    private EmailMessage resetMessage(EmailAddress to, String rawToken) {
        // Built from the configured public origin, never from the request: a Host-header-derived
        // link would let a forged host in the request land in the account holder's inbox.
        String resetUrl = UriComponentsBuilder.fromUriString(emailProperties.publicUrl())
                .path("/reset").queryParam("token", rawToken).toUriString();
        return new EmailMessage(
                to,
                "Reset your password — The Backyard Naturalist",
                "Someone asked to reset the password for your account. To choose a new one, open:\n\n"
                        + resetUrl
                        + "\n\nThe link works for one hour. If you didn't ask for this, ignore this message:"
                        + " your password stays as it is.");
    }

    private String requestPage(Model model, HttpServletRequest request, boolean sent, String error,
                               @Nullable EmailAddress email) {
        model.addAttribute("sent", sent);
        model.addAttribute("message", sent ? SENT_MESSAGE : "");
        model.addAttribute("error", error);
        model.addAttribute("email", Objects.toString(NamedValues.value(email), ""));
        model.addAttribute("challengeSiteKey", challenge.siteKey());
        putCsrf(request, model);
        return "reset-request";
    }

    private static String resetPage(Model model, HttpServletRequest request, String token, String error) {
        model.addAttribute("valid", true);
        model.addAttribute("token", token == null ? "" : token);
        model.addAttribute("error", error);
        model.addAttribute("message", "");
        putCsrf(request, model);
        return "reset";
    }

    private static String invalidLink(Model model) {
        model.addAttribute("valid", false);
        model.addAttribute("token", "");
        model.addAttribute("error", "");
        model.addAttribute("message", INVALID_LINK_MESSAGE);
        return "reset";
    }

    private static void putCsrf(HttpServletRequest request, Model model) {
        CsrfToken csrf = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (csrf != null) {
            model.addAttribute("_csrf", csrf);
        }
    }

    /** Violation names may be scoped (PasswordResetController.reset.<field>); match on the tail. */
    private static boolean refuses(InvariantObservation given, String field) {
        for (Constraint<?> violation : given.violations()) {
            String name = violation.name();
            if (name.equals(field) || name.endsWith("." + field)) {
                return true;
            }
        }
        return false;
    }

    private static String passwordNeeds(InvariantObservation given) {
        List<String> needed = new ArrayList<>();
        for (Constraint<?> violation : given.violations()) {
            String field = violation.name();
            if (field.endsWith("password.length")) {
                needed.add("Your new password needs at least " + RegistrationTransaction.MIN_PASSWORD_LENGTH
                        + " characters.");
            } else if (field.endsWith("password.bytes")) {
                needed.add("Your new password can be at most " + RegistrationTransaction.MAX_PASSWORD_BYTES
                        + " characters.");
            } else if (field.endsWith("password.confirmation")) {
                needed.add("The two passwords must match.");
            }
        }
        if (needed.isEmpty()) {
            return PASSWORD_RULES_MESSAGE;
        }
        return String.join(" ", needed);
    }
}
