package com.naturalist.console;

import com.naturalist.console.admin.AdminProperties;
import com.naturalist.console.auth.CurrentNaturalist;
import com.naturalist.console.auth.IdentifyRateLimitFilter;
import com.naturalist.console.auth.LoginChallengeFilter;
import com.naturalist.console.auth.LoginRateLimitFilter;
import com.naturalist.console.auth.NaturalistPrincipal;
import com.naturalist.console.auth.ObservedAccessDeniedHandler;
import com.naturalist.console.challenge.ChallengeGate;
import com.naturalist.resilience.Resilience;
import com.naturalist.restapi.ProblemResponses;
import com.naturalist.usage.IdentificationBudget;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.RequestMatcherDelegatingAccessDeniedHandler;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.context.support.WebApplicationContextUtils;
import jakarta.servlet.http.HttpServletRequest;

import java.util.LinkedHashMap;

@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(AdminProperties.class)
class SecurityConfiguration {

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, Resilience resilience,
                                    CurrentNaturalist currentNaturalist,
                                    IdentificationBudget identificationBudget,
                                    ChallengeGate challengeGate,
                                    SessionRegistry sessionRegistry,
                                    ProblemResponses problems) throws Exception {
        // The naturalist app's API (ADR-030 D8): a refusal there is a 401 or 403 in the problem shape, never a
        // redirect to the login page or an HTML error page.
        RequestMatcher api = PathPatternRequestMatcher.withDefaults().matcher("/api/**");
        LinkedHashMap<RequestMatcher, AccessDeniedHandler> deniedHandlers = new LinkedHashMap<>();
        deniedHandlers.put(api, new ObservedAccessDeniedHandler((request, response, denied) ->
                problems.write(response, HttpStatus.FORBIDDEN, "You may not do this.")));
        return http
                // Global ceiling on POST /login (auth.login): caps the BCrypt CPU a
                // credential-stuffing run can burn; rejections are observed as withinRate.
                .addFilterBefore(new LoginRateLimitFilter(resilience), UsernamePasswordAuthenticationFilter.class)
                // The bot challenge, after the limits and before the password check (ADR-027 D7).
                .addFilterAfter(new LoginChallengeFilter(challengeGate), LoginRateLimitFilter.class)
                // Per-client ceiling on POST /identify (vision.identification.client, two a
                // minute per address). After AuthorizationFilter, so only a request that already
                // passed authentication, CSRF and the VISION check spends a client permit; a
                // refusal is recorded against the signed-in naturalist (identification-refused).
                .addFilterAfter(new IdentifyRateLimitFilter(resilience, currentNaturalist, identificationBudget),
                        AuthorizationFilter.class)
                .authorizeHttpRequests(auth -> auth
                                // Static assets + entry / self-service auth pages — open to everyone. So is
                                // /error: behind a login, a page that throws redirects to /login instead of
                                // reporting the failure, and a broken login page redirects to itself.
                                .requestMatchers("/", "/css/**", "/js/**", "/images/**", "/error",
                                        "/login", "/register", "/verify", "/reset/**", "/graph").permitAll()
                                // The naturalist app's public reads (ADR-030): the relationship graph and the
                                // insect cards, as the console's /graph and /insects pages are public, and the
                                // clues, which are public reference data and the same for every visitor.
                                .requestMatchers(HttpMethod.GET, "/api/v1/graph", "/api/v1/clues", "/api/v1/insects/**")
                                .permitAll()
                                // The paid vision feature: identification requires the VISION entitlement.
                                // (Anonymous callers are bounced to login; a signed-in BROWSE_ONLY
                                // naturalist gets 403 — they lack the authority.)
                                .requestMatchers(HttpMethod.POST, ObservedAccessDeniedHandler.IDENTIFY)
                                .hasAuthority("VISION")
                                // Member writes (the journal, zones, insect observation notes) need a verified
                                // email: a never-verified registration then owns no content, so the purge
                                // of lapsed registrations (launch 1.5) deletes it whole. A signed-in but
                                // unverified naturalist gets 403, as BROWSE_ONLY does on identify.
                                .requestMatchers(HttpMethod.POST, ObservedAccessDeniedHandler.MEMBER_WRITES)
                                .hasAuthority(NaturalistPrincipal.VERIFIED)
                                // Moving a catalogue photo to another organism is a member write an admin may make
                                // too, and the admin login has no VERIFIED. Which photos either may move is the
                                // command's decision (RankPhotoCommand), not this rule's.
                                .requestMatchers(HttpMethod.POST, ObservedAccessDeniedHandler.RANK_PHOTOS)
                                .hasAnyAuthority(NaturalistPrincipal.VERIFIED, "ROLE_ADMIN")
                                // The shared identify page and its example photos are public, as
                                // GET /insects/identify was; posting a photo to it needs VISION (above).
                                .requestMatchers(HttpMethod.GET, "/identify", "/identification/examples/**").permitAll()
                                // Anonymous browsing of the public catalog: the organism domains, the
                                // field-guide library, the tree of life and the EOL browser. Operational garden domains stay authenticated
                                // (they fall through to anyRequest below).
                                .requestMatchers(HttpMethod.GET,
                                        "/insects/**", "/plants/**", "/arachnids/**",
                                        "/birds", "/reptiles", "/vertebrates", "/vertebrates/**",
                                        "/citations/**", "/concepts/**", "/glossary/**", "/clades", "/clades/**",
                                        "/eol", "/eol/**").permitAll()
                                // A catalogued compound's 3D model, drawn on the public relationship graph (Pat,
                                // 2026-12-25). Only the model: the compound pages stay behind sign-in.
                                .requestMatchers(HttpMethod.GET, "/chemistry/*/structure.sdf").permitAll()
                                // Every stored photo: open here, because the photo decides. A public one is served to
                                // anyone; a private one only to its owner, and anyone else gets the 404 a missing photo
                                // gets (PhotosController), so the route never reveals that a private photo exists.
                                .requestMatchers(HttpMethod.GET, "/photos/**").permitAll()
                                // The naturalist app's static files (ADR-030). Without this matcher an anonymous
                                // visitor is sent to /login before the client loads; what a visitor may read is the
                                // API's decision, not the client's.
                                .requestMatchers(HttpMethod.GET, "/app", "/app/**").permitAll()
                                // Admin console (GET and POST).
                                .requestMatchers(ObservedAccessDeniedHandler.ADMIN).hasRole("ADMIN")
                                // A naturalist's own profile / handle management.
                                .requestMatchers("/naturalists/me/**").authenticated()
                                // Everything else — the journal's pages and the operational domains —
                                // requires a signed-in naturalist.
                                .anyRequest().authenticated()
                )
                // The single-use /verify and /reset tokens travel in a GET query string; never let
                // a browser forward them to a third party in a Referer header.
                .headers(headers -> headers
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.NO_REFERRER))
                        // Page scripts cannot reach a vendor host and forms cannot post elsewhere.
                        // Deliberately not default-src: the templates use inline styles and scripts,
                        // and ADR-027 loads Turnstile's script and frame; a stricter policy is a
                        // template effort of its own (design plan section 8, item 1).
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "connect-src 'self'; form-action 'self'; frame-ancestors 'none'"))
                        .contentTypeOptions(Customizer.withDefaults()))
                // Every 403 to a signed-in caller (and every CSRF refusal) is counted under the rule
                // that refused it, then answered as Spring's default handler would.
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(entryPoint(api, problems))
                        .accessDeniedHandler(new RequestMatcherDelegatingAccessDeniedHandler(deniedHandlers,
                                new ObservedAccessDeniedHandler())))
                .formLogin(form -> form
                                .loginPage("/login")
                                .failureUrl("/login?error")
                                .permitAll()
                )
                .logout(logout -> logout
                                .logoutSuccessUrl("/login?logout")
                                .permitAll()
                )
                // Every login's session is recorded, without a limit on how many, so AccountSessions
                // can end all of an account's sessions (admin suspend, password reset); an ended
                // session is logged out on its next request.
                .sessionManagement(session -> session
                        .maximumSessions(-1)
                        .sessionRegistry(sessionRegistry)
                        .expiredUrl("/login?expired"))
                .build();
    }

    /**
     * An anonymous caller refused under {@code /api/} gets a 401 problem; anyone else is sent to the login page, as
     * form login alone did. Spelled out rather than left to {@code defaultAuthenticationEntryPointFor}: with two
     * entry points registered, Spring picks the first for a request neither matches, and that would answer a
     * console request that does not ask for HTML with the API's 401.
     */
    private static AuthenticationEntryPoint entryPoint(RequestMatcher api, ProblemResponses problems) {
        AuthenticationEntryPoint login = new LoginUrlAuthenticationEntryPoint("/login");
        return (request, response, refused) -> {
            if (api.matches(request)) {
                problems.write(response, HttpStatus.UNAUTHORIZED, "Sign in to do this.");
            } else {
                login.commence(request, response, refused);
            }
        };
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    private static boolean onManagementServer(HttpServletRequest request) {
        return WebServerApplicationContext.hasServerNamespace(
                WebApplicationContextUtils.getWebApplicationContext(request.getServletContext()), "management");
    }

    /**
     * The management server is open, because nothing can reach its port except over the private
     * network, and it exposes only health and read-only metrics. Security's filter also runs there, so
     * without this chain Prometheus would be redirected to the login page. An actuator path anywhere
     * else is refused, including for a signed-in user, so setting the two ports equal by mistake
     * cannot publish the metrics.
     */
    @Bean
    @Order(org.springframework.core.Ordered.HIGHEST_PRECEDENCE)
    SecurityFilterChain managementFilterChain(HttpSecurity http) throws Exception {
        return http
                .securityMatcher(request -> onManagementServer(request)
                        || request.getServletPath().startsWith("/actuator"))
                .authorizeHttpRequests(auth -> auth.anyRequest().access((authentication, context) ->
                        new AuthorizationDecision(onManagementServer(context.getRequest()))))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .build();
    }
}
