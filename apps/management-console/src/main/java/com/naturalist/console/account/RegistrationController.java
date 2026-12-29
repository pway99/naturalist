package com.naturalist.console.account;

import com.naturalist.naturalist.Naturalist;
import com.naturalist.account.AccountCommand;
import com.naturalist.account.DuplicateEmailException;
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
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.RateLimitExceededException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.apache.commons.lang3.StringUtils;

/**
 * Public self-registration and email verification. Both routes are {@code permitAll} in
 * {@link com.naturalist.console.SecurityConfiguration}.
 *
 * <p><strong>Register</strong> runs the two-domain {@link RegistrationTransaction}, then (as
 * post-commit side effects) emails the verification link through the {@link EmailSender} seam
 * and <em>auto-logs-in</em> the new naturalist so they browse immediately as
 * {@code ROLE_NATURALIST} — without {@code VISION}, which arrives on verification.
 *
 * <p><strong>Verify</strong> redeems the token and, if the verifier is the signed-in owner,
 * re-derives their session authorities in place so a self-serve {@code VISION} grant takes
 * effect without a re-login.
 *
 * <p>The programmatic login builds an authenticated token from the freshly-loaded principal
 * (no password re-check — the user just set it) and persists it via the
 * {@link SecurityContextRepository}, rotating the session id first to close the
 * session-fixation window that bypassing the login filter would otherwise leave open.
 */
@Controller
class RegistrationController {

    /** The action the widget declares and the vendor echoes back (ADR-027 D6). */
    private static final String CHALLENGE_ACTION = "register";

    /** What the verify page says about a token it cannot redeem, whatever is wrong with it. */
    private static final String UNUSABLE_LINK =
            "This verification link is invalid or has expired. Request a fresh one from your profile.";

    /** ALWAYS: registration (M11); the valid rows are the baseline a burst of bare links stands out against. */
    private static final Observer observer =
            Observer.forClass(RegistrationController.class, Observer.MonitoringMode.ALWAYS);

    private final RegistrationTransaction registration;
    private final ChallengeGate challenge;
    private final EmailSender emailSender;
    private final EmailProperties emailProperties;
    private final UserDetailsService userDetailsService;
    private final AccountCommand accountCommand;
    private final AccountSessions accountSessions;
    private final SecurityContextRepository securityContextRepository =
            new HttpSessionSecurityContextRepository();

    RegistrationController(RegistrationTransaction registration,
                           ChallengeGate challenge,
                           EmailSender emailSender,
                           EmailProperties emailProperties,
                           UserDetailsService userDetailsService,
                           AccountCommand accountCommand,
                           AccountSessions accountSessions) {
        this.registration = registration;
        this.challenge = challenge;
        this.emailSender = emailSender;
        this.emailProperties = emailProperties;
        this.userDetailsService = userDetailsService;
        this.accountCommand = accountCommand;
        this.accountSessions = accountSessions;
    }

    @GetMapping("/register")
    String form(HttpServletRequest request, Model model) {
        // only whether the parameter is there is read, never its value
        model.addAttribute("registered", request.getParameter("registered") != null);
        model.addAttribute("error", "");
        model.addAttribute("email", "");
        model.addAttribute("publicHandle", "");
        model.addAttribute("givenName", "");
        model.addAttribute("familyName", "");
        model.addAttribute("challengeSiteKey", challenge.siteKey());
        putCsrf(request, model);
        return "register";
    }

    @PostMapping("/register")
    String submit(@RequestParam String email,
                  @RequestParam String password,
                  @RequestParam String publicHandle,
                  @RequestParam String givenName,
                  @RequestParam(required = false) String familyName,
                  HttpServletRequest request, HttpServletResponse response, Model model) {
        // counted first, answered after the challenge: an unverified browser learns nothing about the form it sent
        InvariantObservation given = observer.arguments("submit", i -> i
                .emailAddress(EmailAddress.of(email), "email")
                .notBlank(password, "password")
                .whenNotNull(password, c -> c
                        .atLeast(password.length(), RegistrationTransaction.MIN_PASSWORD_LENGTH,
                                "password.length")
                        .atMost(password.getBytes(StandardCharsets.UTF_8).length,
                                RegistrationTransaction.MAX_PASSWORD_BYTES, "password.bytes"))
                .notBlank(publicHandle, "publicHandle")
                .notBlank(givenName, "givenName")
                .maxLength(familyName, Naturalist.MAX_FAMILY_NAME_LENGTH, "familyName"))
                .observe(Level.INFO);
        // Before the transaction and its rate limits (ADR-027 D7): no vendor call inside a database
        // transaction, and a failed challenge spends none of the budget honest sign-ups share.
        ChallengeVerdict verdict = challenge.verify(request, CHALLENGE_ACTION);
        if (verdict.outcome() == ChallengeVerdict.Outcome.UNAVAILABLE) {
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            response.setHeader("Retry-After", "30");
            return reRender(model, request,
                    "We couldn't confirm your browser just now — please try again in a moment.",
                    email, publicHandle, givenName, familyName);
        }
        if (!verdict.isPassed()) {
            return reRender(model, request, "Please complete the verification and try again.",
                    email, publicHandle, givenName, familyName);
        }

        if (given.isNotValid()) {
            return reRender(model, request, invalidDetailsMessage(given.violations()),
                    email, publicHandle, givenName, familyName);
        }

        RegistrationTransaction.Result result;
        String client = ClientKey.of(request);
        try {
            result = registration.register(
                    client, EmailAddress.of(email), password, publicHandle, givenName, blankToNull(familyName));
        } catch (DuplicateEmailException alreadyRegistered) {
            observer.refused("submit", "emailAvailable").observe(Level.INFO);
            return reRender(model, request,
                    "That email is already registered — try logging in instead.",
                    email, publicHandle, givenName, familyName);
        } catch (InvariantViolationException invalid) {
            // The form's fields passed above, so a rule below this edge refused them; name what it named.
            observer.refused("submit", "registrationAccepted").observe(Level.INFO);
            return reRender(model, request, invalidDetailsMessage(invalid.violations()),
                    email, publicHandle, givenName, familyName);
        } catch (RateLimitExceededException tooMany) {
            observer.refused("submit", "withinRateLimit").observe(Level.WARN);
            response.setStatus(429);
            response.setHeader("Retry-After", "60");
            return reRender(model, request,
                    "Too many sign-ups right now — please try again in a minute.",
                    email, publicHandle, givenName, familyName);
        }

        // Built from the configured public origin, never from the request: a Host-header-derived
        // link would let a forged host in the registration request land in the victim's inbox.
        String verifyUrl = UriComponentsBuilder.fromUriString(emailProperties.publicUrl())
                .path("/verify").queryParam("token", result.rawToken()).toUriString();
        emailSender.send(new EmailMessage(
                result.email(),
                "Verify your email — The Backyard Naturalist",
                "Welcome! Confirm your email address to record sightings and photos and to unlock"
                        + " vision identification:\n\n" + verifyUrl
                        + "\n\nThe link works for 24 hours. If you didn't sign up, ignore this message"
                        + " and don't confirm: the unconfirmed sign-up is removed after 24 hours."));

        autoLogin(NamedValues.value(result.email()), request, response);
        return "redirect:/register?registered";
    }

    /**
     * The emailed link lands here. A GET must never redeem: mail scanners (Outlook SafeLinks,
     * Gmail prefetch) follow links before the user does and would burn the single-use token,
     * leaving the real click to fail as "expired". The page shows the token in a form and the
     * CSRF-protected {@link #verify POST} does the redeeming.
     */
    @GetMapping("/verify")
    String verifyPrompt(@RequestParam(value = "token", required = false) String token,
                        HttpServletRequest request, Model model) {
        if (observer.arguments("verifyPrompt", i -> i.notBlank(token, "token"))
                .observe(Level.INFO)
                .isNotValid()) {
            model.addAttribute("confirm", false);
            model.addAttribute("success", false);
            model.addAttribute("message", "This verification link is missing its token.");
            return "verify";
        }
        model.addAttribute("confirm", true);
        model.addAttribute("token", token);
        model.addAttribute("success", false);
        model.addAttribute("message", "");
        putCsrf(request, model);
        return "verify";
    }

    @PostMapping("/verify")
    String verify(@RequestParam String token,
                  HttpServletRequest request, HttpServletResponse response, Model model) {
        MethodObserver methodObserver = observer.forMethod("verify");
        if (methodObserver.arguments(i -> i
                .notBlank(token, "token"))
                .observe(Level.INFO)
                .isNotValid()) {
            return verifyResult(model, false, UNUSABLE_LINK);
        }
        try {
            accountCommand.verifyEmail(token);
            reDeriveAuthorities(request, response);
        } catch (InvariantViolationException | InvalidTokenException invalidOrExpired) {
            // the command counts which of its rules refused the token; here every refusal has one message
            methodObserver.refused("tokenUsable").observe(Level.INFO);
            return verifyResult(model, false, UNUSABLE_LINK);
        }
        return verifyResult(model, true, "Your email is verified. Vision identification is now available.");
    }

    /** The verify page, answering a redeemed link. */
    private static String verifyResult(Model model, Boolean success, String message) {
        model.addAttribute("confirm", false);
        model.addAttribute("success", success);
        model.addAttribute("message", message);
        return "verify";
    }

    /** Auto-login after registration: a full login transition, so rotate the session id. */
    private void autoLogin(String email, HttpServletRequest request, HttpServletResponse response) {
        UserDetails principal = userDetailsService.loadUserByUsername(email);
        establishSession(principal, request, response, true);
    }

    /**
     * Refresh the signed-in owner's authorities in place after verification (picks up a
     * self-serve VISION grant). No-op when the verifier is anonymous or is the config admin;
     * not a login transition, so the session id is left alone.
     */
    private void reDeriveAuthorities(HttpServletRequest request, HttpServletResponse response) {
        Authentication current = SecurityContextHolder.getContext().getAuthentication();
        if (current == null || !current.isAuthenticated()
                || current instanceof AnonymousAuthenticationToken) {
            return;
        }
        try {
            UserDetails refreshed = userDetailsService.loadUserByUsername(current.getName());
            establishSession(refreshed, request, response, false);
        } catch (UsernameNotFoundException unresolved) {
            // Current principal no longer resolvable here (e.g. the config admin, or an account purged
            // meanwhile) — leave the session as-is. loadUserByUsername counted why (accountKnown /
            // naturalistLinked); this counts that a verified session kept its old authorities (J2).
            observer.refused("reDeriveAuthorities", "principalResolvable").observe(Level.INFO);
        }
    }

    private void establishSession(UserDetails principal, HttpServletRequest request,
                                  HttpServletResponse response, boolean rotateSession) {
        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        if (rotateSession) {
            request.getSession();          // ensure one exists (CSRF usually made it already)
            request.changeSessionId();     // new id → closes the session-fixation window
            accountSessions.register(request, principal);   // so a suspend can end this session too
        }
        securityContextRepository.saveContext(context, request, response);
    }

    private String reRender(Model model, HttpServletRequest request, String error,
                            String email, String publicHandle, String givenName, String familyName) {
        model.addAttribute("registered", false);
        model.addAttribute("error", error);
        model.addAttribute("email", nullToBlank(email));
        model.addAttribute("publicHandle", nullToBlank(publicHandle));
        model.addAttribute("givenName", nullToBlank(givenName));
        model.addAttribute("familyName", nullToBlank(familyName));
        model.addAttribute("challengeSiteKey", challenge.siteKey());
        putCsrf(request, model);
        return "register";
    }

    private static void putCsrf(HttpServletRequest request, Model model) {
        CsrfToken csrf = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (csrf != null) {
            model.addAttribute("_csrf", csrf);
        }
    }

    private static String blankToNull(String value) {
        return StringUtils.defaultIfBlank(value, null);
    }

    private static String nullToBlank(String value) {
        return value == null ? "" : value;
    }

    private static String invalidDetailsMessage(Collection<Constraint<?>> violations) {
        // Violation names are scoped (RegistrationController.submit.<field>); match on the tail.
        List<String> needed = new ArrayList<>();
        for (Constraint<?> violation : violations) {
            String field = violation.name();
            if (field.endsWith("password.length")) {
                needed.add("a password of at least " + RegistrationTransaction.MIN_PASSWORD_LENGTH + " characters");
            } else if (field.endsWith("password.bytes")) {
                needed.add("a password of at most " + RegistrationTransaction.MAX_PASSWORD_BYTES + " characters");
            } else if (field.endsWith(".password")) {
                needed.add("a password");
            } else if (field.endsWith(".email")) {
                needed.add("a valid email");
            } else if (field.endsWith(".publicHandle")) {
                needed.add("an unused handle");
            } else if (field.endsWith(".givenName")) {
                needed.add("a first name");
            } else if (field.endsWith(".familyName")) {
                needed.add("a last name of at most " + Naturalist.MAX_FAMILY_NAME_LENGTH + " characters");
            }
        }
        if (needed.isEmpty()) {
            // A violation raised below the registration boundary (e.g. the naturalists domain
            // rejecting a taken handle) — name nothing we cannot vouch for.
            return "Please check your details: a valid email, a password of at least "
                    + RegistrationTransaction.MIN_PASSWORD_LENGTH + " characters, and an unused handle are required.";
        }
        return "Please check your details — we need " + String.join(", ", needed) + ".";
    }
}
