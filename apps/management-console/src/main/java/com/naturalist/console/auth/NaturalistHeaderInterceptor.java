package com.naturalist.console.auth;

import com.naturalist.usage.UsageQuery;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Objects;

/**
 * Publishes the current session identity and CSRF token as plain request attributes for
 * the shared {@code layout/page.jte} header, which is compiled against every domain-console
 * classpath and so may not reference Spring-Security or app-package types. Identity is read
 * through the {@link CurrentNaturalistView} seam.
 */
@Component
public class NaturalistHeaderInterceptor implements HandlerInterceptor {

    static final String DISPLAY_NAME = "naturalistDisplayName";
    static final String AUTHENTICATED = "naturalistAuthenticated";

    /** Request-attribute key: the session holds {@code ROLE_ADMIN}, so the header shows the Admin menu. */
    static final String ADMIN = "naturalistAdmin";

    /** Request-attribute key: the session holds the {@code VISION} authority (a {@code Boolean}); the journal form reads it. */
    static final String HAS_VISION = "naturalist.hasVision";
    static final String CSRF_PARAM = "naturalistCsrfParam";
    static final String CSRF_TOKEN = "naturalistCsrfToken";

    /** Header label for an authenticated session with no naturalist identity (the config admin). */
    static final String ADMIN_LABEL = "Administrator";

    /** Request-attribute key read by insects-console (same literal, by convention). */
    static final String CURRENT_NATURALIST_NAME = "naturalist.currentNaturalistName";

    /** Request-attribute key driving the console-wide unacknowledged-alert banner. */
    static final String USAGE_ALERTS_PENDING = "usageAlertsPending";

    private final UsageQuery usageQuery;

    NaturalistHeaderInterceptor(UsageQuery usageQuery) {
        this.usageQuery = Objects.requireNonNull(usageQuery, "usageQuery");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        boolean authenticated = CurrentNaturalistView.isAuthenticated();
        String displayName = CurrentNaturalistView.displayName();
        if (displayName == null && authenticated) {
            // Authenticated but no NaturalistPrincipal == the config admin; give it a label.
            displayName = ADMIN_LABEL;
        }
        request.setAttribute(DISPLAY_NAME, displayName);
        request.setAttribute(AUTHENTICATED, authenticated);
        boolean admin = CurrentNaturalistView.isAdmin();
        request.setAttribute(ADMIN, admin);
        request.setAttribute(HAS_VISION, CurrentNaturalistView.hasVision());
        request.setAttribute(CURRENT_NATURALIST_NAME, CurrentNaturalistView.currentNaturalistSlug());
        CsrfToken csrf = CurrentNaturalistView.csrfToken();
        if (csrf != null) {
            request.setAttribute(CSRF_PARAM, csrf.getParameterName());
            request.setAttribute(CSRF_TOKEN, csrf.getToken());
        }
        // Admin-only: don't leak operational alert state to anonymous or non-ADMIN
        // visitors, and don't even pay for activeAlerts() on their behalf.
        request.setAttribute(USAGE_ALERTS_PENDING,
                admin && !usageQuery.activeAlerts().isEmpty());
        request.setAttribute("insectSection", request.getRequestURI().startsWith("/insects"));
        HttpSession session = request.getSession(false);
        request.setAttribute("collectionLens",
                session != null && Boolean.TRUE.equals(session.getAttribute("insects.collectionLens")));
        String uri = request.getRequestURI();
        String queryString = request.getQueryString();
        request.setAttribute("requestUri", queryString == null ? uri : uri + "?" + queryString);
        return true;
    }
}
