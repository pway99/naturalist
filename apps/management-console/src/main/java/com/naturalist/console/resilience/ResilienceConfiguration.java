package com.naturalist.console.resilience;

import com.naturalist.authority.eol.ZenodoHierarchyPublications;
import com.naturalist.clues.ClueQueryImpl;
import com.naturalist.metrics.prometheus.PrometheusMetricsSource;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.ResilienceConfig;
import com.naturalist.resilience.ResilienceConfig.CircuitBreakerConfig;
import com.naturalist.resilience.ResilienceConfig.RateLimiterConfig;
import com.naturalist.resilience.ResilienceConfig.TimeoutClass;
import com.naturalist.resilience.ResilienceConfig.TimeoutConfig;
import com.naturalist.resilience.resilience4j.Resilience4jResilience;
import com.naturalist.textgeneration.anthropic.AnthropicTextGenerationService;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.List;

/**
 * Composition root for the resilience strategies referenced by
 * {@code @Resilient(name = ...)} call sites in the assembled application.
 *
 * <h2>Registered strategies</h2>
 * <ul>
 *   <li><b>{@code catalog.fanout}</b> — bounds each
 *       {@code Catalog.findReferencesTo} provider invocation: a 200&nbsp;ms
 *       timeout (a fan-out is on the request path; anything slower belongs on
 *       a worker) plus a circuit breaker so a consistently failing provider
 *       stops being called for thirty seconds before the next probe.</li>
 *   <li><b>{@code clues.lookup}</b> — bounds the whole lookup of an organism's clues
 *       ({@code ClueQueryImpl.STRATEGY}), a handful of reads on the request path: breaker around a one-second
 *       timeout around a {@code BulkheadConfig} permit (3 concurrent, 250&nbsp;ms wait), no retry. The permit
 *       is inside the timeout because a timeout does not stop the work it gives up on: an abandoned lookup keeps
 *       its permit until its work ends, so slow lookups hold three of the pool's connections at most, besides
 *       what {@code catalog.fanout} gave up on. Clues are an extra to a page that is whole without them, so a slow or failing
 *       database is answered as "could not be loaded" and the page stands. The graph's own
 *       {@code catalog.fanout} still bounds each domain's links inside it.</li>
 *   <li><b>{@code eol.hierarchy.publications}</b> — bounds the daily DH release check's Zenodo request
 *       ({@code ZenodoHierarchyPublications.STRATEGY}): a 20&nbsp;s timeout of class {@code BACKGROUND}, since the
 *       check runs on a schedule and no visitor waits on it (Pat's ruling on PL-30), over the adapter's own
 *       5&nbsp;s connect and 10&nbsp;s request timeouts. A timeout answers {@code UNKNOWN} and the next daily run is
 *       the retry, so no retry and no breaker.</li>
 *   <li><b>{@code image.store}</b> — bounds every {@code FilesystemImageStore}
 *       operation (declared by {@code FilesystemImageStore.STRATEGY}): a 2&nbsp;s
 *       timeout, the full request-path ceiling, since serving a stored photo is
 *       a request-path call. Reads also take a {@code BulkheadConfig} permit
 *       (16 concurrent, 1&nbsp;s wait) for the lookup only: the photo streams to
 *       the client afterwards, never buffered whole (PL-16). A read past the cap
 *       is refused with the kernel {@code BulkheadFullException}, which the
 *       consoles answer with 503.</li>
 *   <li><b>{@code image.store.write}</b> — bounds a {@code FilesystemImageStore.store}
 *       (declared by {@code FilesystemImageStore.WRITE_STRATEGY}), which decodes the upload,
 *       re-encodes the photo and its tile, and writes both: heap and CPU heavy, so a
 *       {@code BulkheadConfig} of two concurrent stores (2&nbsp;s wait) under a 10&nbsp;s
 *       timeout of class {@code UPLOAD}. A third concurrent store is refused with the
 *       kernel {@code BulkheadFullException}, and a failed or timed-out store removes both files.</li>
 *   <li><b>{@code vision.identification}</b> — bounds the Anthropic vision API
 *       call in {@code AnthropicVisionService}. Of class {@code BACKGROUND}
 *       and given the full {@link ResilienceConfig#MAX_BACKGROUND_TIMEOUT}: the
 *       call runs only on ecology's identification worker, never on a request
 *       thread (a submit saves the request and answers at once), and a reply
 *       often takes 25–45&nbsp;s. Also carries a {@code RateLimiterConfig}
 *       capping the strategy at three requests per minute with a zero
 *       timeout. The permit is acquired once per identification by
 *       {@code IdentificationCommandImpl} — before the vision call, not
 *       inside {@code AnthropicVisionService}, and not once per vision turn
 *       — so "3/min" genuinely means three identifications per minute. A
 *       caller over the limit is rejected immediately with the kernel
 *       {@code RateLimitExceededException}, never the vendor
 *       {@code RequestNotPermitted}, rather than queued. A {@code BulkheadConfig}
 *       then allows two identifications in flight at once with zero wait, taken
 *       in the same core class right after the rate gate; a third concurrent
 *       call is refused with the kernel {@code BulkheadFullException} (surfaced
 *       as {@code IdentificationRefused.Reason.BUSY}) before any budget is
 *       reserved.</li>
 *   <li><b>{@code textgeneration.enrichment}</b> — bounds the model call in
 *       {@code AnthropicTextGenerationService} that writes a rank's descriptions: class {@code UPLOAD}
 *       with the full {@link ResilienceConfig#MAX_UPLOAD_TIMEOUT}, since a generated description is slow
 *       and the one request-path call (a new rank's required field) shares it with the background calls.</li>
 *   <li><b>{@code vision.identification.client}</b> — the per-client ceiling
 *       {@code IdentifyRateLimitFilter} takes on {@code POST /identify}, after
 *       authorization: two a minute per client (keyed by the remote address through
 *       {@code RateLimiter.forKey}), shared across the organism domains and deliberately
 *       below the global three, so one address can never hold every shared slot.
 *       Rejections are a {@code 303} to {@code /identify?limit=RATE}, observed as
 *       {@code withinClientRate}.</li>
 *   <li><b>{@code auth.login}</b> / <b>{@code auth.login.client}</b> — the pair of
 *       ceilings {@code LoginRateLimitFilter} takes on {@code POST /login} ahead of the
 *       password check: ten attempts a minute per client (keyed by the remote address
 *       through {@code RateLimiter.forKey}), then 600 a minute system-wide, so one abuser
 *       is cut off on their own and a key-rotating run still cannot burn a BCrypt round
 *       per guess without bound. Rejections are {@code 429}, observed as
 *       {@code withinClientRate} / {@code withinRate}; the targeted response to one
 *       persistent abuser remains {@code AccountCommand.suspend}.</li>
 *   <li><b>{@code auth.register}</b> / <b>{@code auth.register.client}</b> — the same
 *       pair for sign-ups, taken by {@code RegistrationTransaction} before any validation
 *       or encoding: three a minute per client, sixty a minute system-wide. Every
 *       registration emails an address nobody has proven they own, so an unbounded
 *       endpoint is a mail-bombing primitive.</li>
 *   <li><b>{@code auth.reset}</b> / <b>{@code auth.reset.client}</b> — the same pair for
 *       password-reset requests ({@code POST /reset/request}), taken by
 *       {@code PasswordResetCommand.request}: three a minute per client, sixty a minute
 *       system-wide. Each request may email an address, so it carries the same mail-bombing
 *       bound as sign-up.</li>
 *   <li><b>{@code auth.reset.redeem}</b> / <b>{@code auth.reset.redeem.client}</b> — a separate
 *       pair for redeeming a reset token ({@code POST /reset}), taken by
 *       {@code PasswordResetCommand.reset}: ten a minute per client, 600 a minute system-wide,
 *       sized like login to bound BCrypt work. A redeem sends no mail, and on its own budget a
 *       burst of junk-token posts cannot spend the request budget that recovery needs.</li>
 *   <li><b>{@code challenge.verify}</b> — the bot-challenge round trip: breaker around a
 *       two-second timeout around one retry. An open breaker or a timeout comes back as
 *       {@code UNAVAILABLE} and the caller fails closed (ADR-027 D6).</li>
 *   <li><b>{@code metrics.query}</b> — each Prometheus query {@code /metrics} makes:
 *       breaker around a two-second timeout (the kernel ceiling), no retry. A page load makes about ten
 *       queries, so a hung Prometheus opens the breaker within one page and the rest of the
 *       page renders "did not answer" at once.</li>
 * </ul>
 *
 * <p>What "client" means is a deployment decision, not a header the app reads:
 * {@code HttpServletRequest.getRemoteAddr()} is the TCP peer unless Spring Boot's
 * {@code server.request.header.forwarded.strategy} is set for a trusted proxy. See
 * {@code apps/CLAUDE.md}, "Client identity behind a proxy".
 *
 * <h2>Status — the marker is not load-bearing</h2>
 * There is no AOP weaver. {@code @Resilient} triggers no interception; a call
 * is protected only where a class takes a {@link Resilience} constructor
 * parameter and wraps the call through the facade itself. The annotation
 * declares <em>where the boundary is</em>, which the call site then honours —
 * a split that lets {@code RdbmsCatalog} apply its strategy per-provider
 * inside the fan-out loop rather than around the whole method, and keeps
 * request-path calls off the timeout adapter's worker pool except where that
 * hop is intended.
 *
 * <p>Two gates keep the declaration and the code honest, replacing the weaver
 * that would otherwise be needed to make the marker mean something:
 * {@link ResilienceNameValidator} fails boot when a declared name resolves to
 * no config, and {@code ResilienceComplianceTest} fails the build when a
 * declaring class never reaches the facade at all.
 *
 * <h2>Diagnostics surface</h2>
 * The set of registered strategy names is published through the secure
 * {@code /admin/resilience} console page rather than at-startup logs — a
 * deliberate choice to keep operational state behind authentication and avoid
 * pushing diagnostic data into a log aggregator.
 */
@Configuration
public class ResilienceConfiguration {

    @Bean
    TimeoutConfig catalogFanoutTimeout() {
        return new TimeoutConfig("catalog.fanout", Duration.ofMillis(200));
    }

    @Bean
    CircuitBreakerConfig catalogFanoutCircuitBreaker() {
        return new CircuitBreakerConfig(
                "catalog.fanout",
                50.0f,
                Duration.ofMillis(200),
                80.0f,
                Duration.ofSeconds(30),
                5);
    }

    @Bean
    TimeoutConfig cluesLookupTimeout() {
        return new TimeoutConfig(ClueQueryImpl.STRATEGY, Duration.ofSeconds(1));
    }

    @Bean
    CircuitBreakerConfig cluesLookupCircuitBreaker() {
        return new CircuitBreakerConfig(
                ClueQueryImpl.STRATEGY,
                50.0f,
                Duration.ofSeconds(1),
                80.0f,
                Duration.ofSeconds(30),
                5);
    }

    @Bean
    ResilienceConfig.BulkheadConfig cluesLookupBulkhead() {
        // A lookup that timed out still runs, and holds a pooled connection until its query ends. Taken inside the
        // timeout, the permit is held as long, so slow lookups take three connections at most and the graph keeps
        // the rest. A fourth lookup waits 250 ms, time for a healthy one to end, and is then answered as not complete.
        return new ResilienceConfig.BulkheadConfig(ClueQueryImpl.STRATEGY, 3, Duration.ofMillis(250));
    }

    @Bean
    TimeoutConfig visionIdentificationTimeout() {
        return new TimeoutConfig("vision.identification", ResilienceConfig.MAX_BACKGROUND_TIMEOUT,
                TimeoutClass.BACKGROUND);
    }

    @Bean
    TimeoutConfig textGenerationTimeout() {
        return new TimeoutConfig(AnthropicTextGenerationService.STRATEGY, ResilienceConfig.MAX_UPLOAD_TIMEOUT, TimeoutClass.UPLOAD);
    }

    @Bean
    RateLimiterConfig visionRateLimit() {
        return new RateLimiterConfig("vision.identification", 3, Duration.ofMinutes(1), Duration.ZERO);
    }

    @Bean
    Resilience resilience(List<ResilienceConfig> configs) {
        return new Resilience4jResilience(configs);
    }

    @Bean
    ApplicationRunner resilienceNameValidator(ApplicationContext context, Resilience resilience) {
        return new ResilienceNameValidator(context, resilience);
    }

    @Bean
    ResilienceConfig.RateLimiterConfig authLoginRateLimit() {
        // Global ceiling on authentication attempts: caps the BCrypt CPU a credential-stuffing run
        // can burn and bounds the badCredentials metric's worst case. Sized so real users never
        // see it; the targeted response to one abuser is AccountCommand.suspend, not this. A
        // backstop behind the edge and the challenge (ADR-027 D5): about ten hashes a second.
        return new RateLimiterConfig("auth.login", 600, Duration.ofMinutes(1), Duration.ZERO);
    }

    @Bean
    ResilienceConfig.RateLimiterConfig authRegisterRateLimit() {
        // Global ceiling on sign-ups: each registration sends an email to an address nobody has
        // proven they own, so an unbounded /register is a mail-bombing primitive against third
        // parties. A backstop behind the edge and the challenge (ADR-027 D5): a workshop of thirty
        // signing up together stays under it, and outbound mail stays bounded at sixty a minute.
        return new RateLimiterConfig("auth.register", 60, Duration.ofMinutes(1), Duration.ZERO);
    }

    @Bean
    ResilienceConfig.RateLimiterConfig authLoginClientRateLimit() {
        // Per-client ceiling on authentication attempts (LoginRateLimitFilter keys it by remote
        // address): ten guesses a minute is generous for a person who mistyped and useless for
        // a dictionary. The global auth.login ceiling above still bounds a key-rotating attacker.
        return new RateLimiterConfig("auth.login.client", 10, Duration.ofMinutes(1), Duration.ZERO);
    }

    @Bean
    ResilienceConfig.RateLimiterConfig authRegisterClientRateLimit() {
        // Per-client ceiling on sign-ups (RegistrationTransaction keys it by the client key the
        // controller derives from the remote address): three a minute from one address covers
        // a household or a classroom; more is a script. The global auth.register ceiling stays.
        return new RateLimiterConfig("auth.register.client", 3, Duration.ofMinutes(1), Duration.ZERO);
    }

    @Bean
    ResilienceConfig.RateLimiterConfig authResetRateLimit() {
        // Global ceiling on password resets: each request may email an address, so the same
        // mail-bombing bound as sign-up applies.
        return new RateLimiterConfig("auth.reset", 60, Duration.ofMinutes(1), Duration.ZERO);
    }

    @Bean
    ResilienceConfig.RateLimiterConfig authResetClientRateLimit() {
        // Per-client ceiling on password resets, keyed like sign-up: three a minute from one
        // address covers a household; more is a script.
        return new RateLimiterConfig("auth.reset.client", 3, Duration.ofMinutes(1), Duration.ZERO);
    }

    @Bean
    ResilienceConfig.RateLimiterConfig authResetRedeemRateLimit() {
        // Global ceiling on redeeming reset tokens: no mail is sent, so it is sized like auth.login
        // to bound the BCrypt work a run of posts can cause, and kept apart from auth.reset so
        // junk-token posts never spend the budget that sends recovery mail.
        return new RateLimiterConfig("auth.reset.redeem", 600, Duration.ofMinutes(1), Duration.ZERO);
    }

    @Bean
    ResilienceConfig.RateLimiterConfig authResetRedeemClientRateLimit() {
        // Per-client ceiling on redeeming reset tokens, like auth.login.client: ten a minute is
        // generous for a person retyping a password and useless for guessing tokens.
        return new RateLimiterConfig("auth.reset.redeem.client", 10, Duration.ofMinutes(1), Duration.ZERO);
    }

    @Bean
    TimeoutConfig challengeVerifyTimeout() {
        // The whole verification, retry included (ADR-027 D6): a sign-up waits no longer than this.
        return new TimeoutConfig("challenge.verify", Duration.ofSeconds(2));
    }

    @Bean
    ResilienceConfig.RetryConfig challengeVerifyRetry() {
        // One retry for a transient vendor error; the adapter's idempotency key keeps it from
        // spending the single-use token twice.
        return new ResilienceConfig.RetryConfig("challenge.verify", 2, Duration.ofMillis(200));
    }

    @Bean
    CircuitBreakerConfig challengeVerifyCircuitBreaker() {
        return new CircuitBreakerConfig(
                "challenge.verify",
                50.0f,
                Duration.ofMillis(1500),
                80.0f,
                Duration.ofSeconds(30),
                5);
    }

    @Bean
    TimeoutConfig metricsQueryTimeout() {
        return new TimeoutConfig(PrometheusMetricsSource.STRATEGY, Duration.ofSeconds(2));
    }

    @Bean
    CircuitBreakerConfig metricsQueryCircuitBreaker() {
        return new CircuitBreakerConfig(
                PrometheusMetricsSource.STRATEGY,
                50.0f,
                Duration.ofMillis(1500),
                80.0f,
                Duration.ofSeconds(30),
                4);
    }

    @Bean
    TimeoutConfig eolHierarchyPublicationsTimeout() {
        // The daily release check's whole Zenodo request: background work, over the adapter's 5 s connect and
        // 10 s request timeouts with room for Zenodo's redirect; a timeout answers UNKNOWN.
        return new TimeoutConfig(ZenodoHierarchyPublications.STRATEGY, Duration.ofSeconds(20), TimeoutClass.BACKGROUND);
    }

    @Bean
    TimeoutConfig imageStoreTimeout() {
        return new TimeoutConfig(FilesystemImageStore.STRATEGY, Duration.ofSeconds(2));
    }

    @Bean
    TimeoutConfig imageStoreWriteTimeout() {
        // Decode, resize and encode a phone photo twice, then write both; an upload, so past the ordinary ceiling.
        return new TimeoutConfig(FilesystemImageStore.WRITE_STRATEGY, Duration.ofSeconds(10), TimeoutClass.UPLOAD);
    }

    @Bean
    ResilienceConfig.BulkheadConfig imageStoreWriteBulkhead() {
        // A decode holds a raster of up to about twice the target edge squared, twice per store: two at once
        // is the heap this app budgets for it, and a third waits up to 2 s before it is refused.
        return new ResilienceConfig.BulkheadConfig(FilesystemImageStore.WRITE_STRATEGY, 2, Duration.ofSeconds(2));
    }

    @Bean
    ResilienceConfig.BulkheadConfig visionBulkhead() {
        // Two identifications in flight at once, zero wait: one more than a single honest use, and
        // a ceiling on how many vision calls a burst can hold open against the model credential.
        return new ResilienceConfig.BulkheadConfig("vision.identification", 2, Duration.ZERO);
    }

    @Bean
    ResilienceConfig.RateLimiterConfig visionClientRateLimit() {
        // Per-client ceiling on identification (IdentifyRateLimitFilter keys it by remote address):
        // two a minute, below the global three, so one address can never hold every shared slot.
        return new RateLimiterConfig("vision.identification.client", 2, Duration.ofMinutes(1), Duration.ZERO);
    }

    @Bean
    ResilienceConfig.BulkheadConfig imageStoreBulkhead() {
        // A read is a lookup (stat plus the first 12 bytes); the photo itself streams afterwards, outside
        // the permit, so the heap no longer depends on this cap (PL-16). It bounds concurrent filesystem
        // lookups: past 16, a read waits up to 1 s, then is refused (503) rather than queued without bound.
        return new ResilienceConfig.BulkheadConfig(FilesystemImageStore.STRATEGY, 16, Duration.ofSeconds(1));
    }
}
