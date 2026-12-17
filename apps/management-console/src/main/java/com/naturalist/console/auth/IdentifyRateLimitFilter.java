package com.naturalist.console.auth;

import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.RateLimitExceededException;
import com.naturalist.resilience.RateLimiter;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.Resilient;
import com.naturalist.usage.IdentificationBudget;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

import java.util.Arrays;
import java.util.Objects;

/**
 * A per-client ceiling on identification, ahead of the controllers: every {@code POST /identify}
 * (the one identify page every organism domain shares) takes one {@code vision.identification.client}
 * permit for the request's {@link ClientKey} -- two a minute per address -- and past it is redirected
 * ({@code 303 See Other}) to {@code /identify?limit=RATE} without reaching the controller, the budget
 * or the vendor (ADR-028 spend layer 4). The old {@code POST /insects/identify} takes no permit: it
 * only redirects ({@code 307}) to {@code /identify}, which takes it, so a cached form is charged once.
 * The journal's forms share that permit: a sighting submit ({@code POST /journal/sightings/new} or
 * {@code /journal/sightings/{id}/edit}) takes it only when its form carries an identify row, and a retry of a queued
 * identification ({@code POST /journal/identifications/{id}/retry}) always does; each is redirected back to the page
 * it was posted from with {@code ?limit=RATE}. A plain sighting asks no model and takes none.
 * A redirect, not a {@code 429}: the upload script submits by {@code fetch} and follows a redirect;
 * the identify page already words {@code RATE}.
 *
 * <p>The path is matched by Spring Security's {@link PathPatternRequestMatcher}, against the
 * path within the application as both the container and MockMvc present it, never against
 * {@code getServletPath()}, which MockMvc leaves empty.
 *
 * <p>Two a minute is deliberately below the global {@code vision.identification} three a
 * minute, so one address can never hold every shared slot. That global gate and the
 * {@code vision.identification} bulkhead stay in the core, where they bound every caller;
 * this filter only keeps one address from spending them all. What "client" means is ADR-027
 * D4: the container-rewritten remote address, never a header the app reads.
 *
 * <p>The decision is observed as {@code withinClientRate}, in the default {@code ON_FAILURE} mode
 * (M11): each violation is the flood signal. Nothing is logged: the client key is personal data and is never a metric tag
 * (unbounded cardinality), so the observer's count is the whole record of the address. A refusal
 * of a signed-in naturalist is also recorded against that naturalist through
 * {@link IdentificationBudget#refused} -- the name and the time, for client relations; an
 * anonymous caller cannot reach this path past the VISION check. Constructed by
 * {@code SecurityConfiguration} directly (not a bean) so it sits in the security chain exactly
 * once; it declares {@code @Resilient} and reaches the facade in its constructor, satisfying
 * both resilience gates.
 */
public @Resilient(name = IdentifyRateLimitFilter.STRATEGY)
final class IdentifyRateLimitFilter extends OncePerRequestFilter {
    static final String STRATEGY = "vision.identification.client";

    private static final RequestMatcher IDENTIFY = PathPatternRequestMatcher.withDefaults()
            .matcher(HttpMethod.POST, "/identify");

    /** The journal's sighting forms: only a submit whose form carries an identify row asks the model. */
    private static final RequestMatcher JOURNAL_NEW = PathPatternRequestMatcher.withDefaults()
            .matcher(HttpMethod.POST, "/journal/sightings/new");
    private static final RequestMatcher JOURNAL_EDIT = PathPatternRequestMatcher.withDefaults()
            .matcher(HttpMethod.POST, "/journal/sightings/{id}/edit");
    /** A retry of a queued identification always asks the model again. */
    private static final RequestMatcher JOURNAL_RETRY = PathPatternRequestMatcher.withDefaults()
            .matcher(HttpMethod.POST, "/journal/identifications/{id}/retry");

    /** The sighting form's per-row mode field, and the value of a row that identifies from a photo. */
    private static final String ROW_MODE = "participantMode";
    private static final String IDENTIFY_MODE = "identify";

    private static final Observer observer = Observer.forClass(IdentifyRateLimitFilter.class);

    private final RateLimiter perClient;
    private final CurrentNaturalist currentNaturalist;
    private final IdentificationBudget budget;

    public IdentifyRateLimitFilter(Resilience resilience, CurrentNaturalist currentNaturalist,
                                   IdentificationBudget budget) {
        this.perClient = Objects.requireNonNull(resilience, "resilience").rateLimiter(STRATEGY);
        this.currentNaturalist = Objects.requireNonNull(currentNaturalist, "currentNaturalist");
        this.budget = Objects.requireNonNull(budget, "budget");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        String back = refusedLocation(request);
        if (back == null) {
            chain.doFilter(request, response);
            return;
        }
        boolean clientPermitted = acquire(perClient.forKey(ClientKey.of(request)));
        observer.state("doFilterInternal", i -> i.isTrue(clientPermitted, "withinClientRate"))
                .observe(Level.WARN);
        if (!clientPermitted) {
            currentNaturalist.name().ifPresent(budget::refused);
            response.setStatus(HttpServletResponse.SC_SEE_OTHER);
            response.setHeader("Location", request.getContextPath() + back);
            return;
        }
        chain.doFilter(request, response);
    }

    /**
     * Where a refused request goes back to ({@code ?limit=RATE} on the form it was posted from), or null when this
     * request takes no permit. Reading {@code participantMode} makes the container parse a multipart form, which the
     * controller then reads from the same parsed parts.
     */
    private static @Nullable String refusedLocation(HttpServletRequest request) {
        if (IDENTIFY.matches(request)) {
            return "/identify?limit=RATE";
        }
        if (JOURNAL_NEW.matches(request) && identifiesFromAPhoto(request)) {
            return "/journal/sightings/new?limit=RATE";
        }
        if (JOURNAL_EDIT.matches(request) && identifiesFromAPhoto(request)) {
            return pathWithinApplication(request, "") + "?limit=RATE";
        }
        if (JOURNAL_RETRY.matches(request)) {
            return pathWithinApplication(request, "/retry") + "?limit=RATE";
        }
        return null;
    }

    private static boolean identifiesFromAPhoto(HttpServletRequest request) {
        String[] modes = request.getParameterValues(ROW_MODE);
        return modes != null && Arrays.asList(modes).contains(IDENTIFY_MODE);
    }

    /** The request's path within the application with {@code suffix} removed: the page the form was posted from. */
    private static String pathWithinApplication(HttpServletRequest request, String suffix) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.endsWith(suffix) ? path.substring(0, path.length() - suffix.length()) : path;
    }

    private static boolean acquire(RateLimiter limiter) {
        try {
            limiter.execute(() -> {
            });
            return true;
        } catch (RateLimitExceededException rejected) {
            return false;
        }
    }
}
