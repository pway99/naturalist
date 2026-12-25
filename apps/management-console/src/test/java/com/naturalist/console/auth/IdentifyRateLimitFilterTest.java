package com.naturalist.console.auth;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.naturalist.Naturalist;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.ResilienceConfig.RateLimiterConfig;
import com.naturalist.resilience.resilience4j.Resilience4jResilience;
import com.naturalist.usage.UsageCounterName;
import com.naturalist.usage.UsageEvent;
import com.naturalist.usage.UsageEventTestEntitySource;
import com.naturalist.usage.UsagesTestContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link IdentifyRateLimitFilter} over the real Resilience4j adapter -- no Spring context. Two
 * permits a minute per client address on {@code POST /identify}, the one identify page every organism domain
 * shares: is the third redirected to the identify page's {@code RATE} notice before it reaches the chain, does each
 * address keep its own budget, are other requests (the old {@code /insects/identify} redirect among them) untouched,
 * and is each refusal observed --
 * and recorded against the signed-in naturalist, if there is one. The refusal is recorded by the real
 * usage {@code IdentificationBudget} from {@link UsagesTestContext}, and read back from the usage event log.
 */
class IdentifyRateLimitFilterTest {

    private static final String WITHIN_CLIENT_RATE = "IdentifyRateLimitFilter.doFilterInternal.withinClientRate";

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-08-25T10:00:00Z"), ZoneOffset.UTC);

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    private Optional<NaturalistName> signedIn = Optional.empty();
    private IdentifyRateLimitFilter filter;

    @BeforeEach
    void setUp() {
        Resilience resilience = new Resilience4jResilience(List.of(
                new RateLimiterConfig(IdentifyRateLimitFilter.STRATEGY, 2, Duration.ofMinutes(1), Duration.ZERO)));
        CurrentNaturalist current = new CurrentNaturalist() {
            @Override
            public Optional<NaturalistName> name() {
                return signedIn;
            }

            @Override
            public Optional<Naturalist> naturalist() {
                return Optional.empty();
            }
        };
        filter = new IdentifyRateLimitFilter(resilience, current,
                UsagesTestContext.create(nte, 80, CLOCK).identificationBudget());
    }

    @Test
    void postIdentify_overClientLimit_redirectsToIdentifyLimitRate() throws Exception {
        assertThat(identify("10.0.0.1", "/identify").getStatus()).isEqualTo(200);
        assertThat(identify("10.0.0.1", "/identify").getStatus()).isEqualTo(200);

        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse refused = send("POST", "10.0.0.1", "/identify", chain);

        assertThat(refused.getStatus()).isEqualTo(303);
        assertThat(refused.getHeader("Location")).isEqualTo("/identify?limit=RATE");
        assertThat(chain.getRequest()).as("the refused request never reaches the chain").isNull();
        assertThat(nte.counts().violations(WITHIN_CLIENT_RATE)).hasSize(1);

        assertThat(nte.counts().violations("IdentifyRateLimitFilter.acquire.permitGranted")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("warn"));
    }

    @Test
    void anotherAddress_hasItsOwnBudget() throws Exception {
        identify("10.0.0.1", "/identify");
        identify("10.0.0.1", "/identify");
        identify("10.0.0.1", "/identify");

        assertThat(identify("10.0.0.2", "/identify").getStatus()).isEqualTo(200);
    }

    /**
     * The old per-domain address only redirects (307) to {@code /identify}, which takes the permit; counting it too
     * would charge a cached form twice for one identification.
     */
    @Test
    void oldInsectsIdentifyPost_takesNoPermit() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(identify("10.0.0.1", "/insects/identify").getStatus()).isEqualTo(200);
        }

        assertThat(identify("10.0.0.1", "/identify").getStatus()).isEqualTo(200);
        assertThat(nte.counts().violations(WITHIN_CLIENT_RATE)).isEmpty();
    }

    @Test
    void otherRequests_areNotCounted() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(send("GET", "10.0.0.1", "/identify", new MockFilterChain()).getStatus()).isEqualTo(200);
            assertThat(send("POST", "10.0.0.1", "/journal/sightings/new", new MockFilterChain()).getStatus())
                    .isEqualTo(200);
        }

        assertThat(identify("10.0.0.1", "/identify").getStatus()).isEqualTo(200);
        assertThat(nte.counts().violations(WITHIN_CLIENT_RATE)).isEmpty();
    }

    /**
     * A per-client refusal of a signed-in naturalist is recorded against that naturalist -- the
     * name and nothing else, never the address -- for client relations; a permitted request
     * records nothing.
     */
    @Test
    void refusal_isRecordedAgainstTheSignedInNaturalist() throws Exception {
        NaturalistName pat = NaturalistName.of("pat");
        signedIn = Optional.of(pat);
        identify("10.0.0.1", "/identify");
        identify("10.0.0.1", "/identify");
        assertThat(refusals()).as("permitted requests record no refusal").isEmpty();

        identify("10.0.0.1", "/identify");

        assertThat(refusals()).containsExactly(pat);
    }

    @Test
    void refusal_withNoSignedInNaturalist_recordsNothing() throws Exception {
        identify("10.0.0.1", "/identify");
        identify("10.0.0.1", "/identify");

        assertThat(identify("10.0.0.1", "/identify").getStatus()).isEqualTo(303);
        assertThat(refusals()).isEmpty();
    }

    @Test
    void journalForm_withAnIdentifyRow_isRateLimitedBackToItsForm() throws Exception {
        assertThat(journal("10.0.0.1", "/journal/sightings/new", "identify").getStatus()).isEqualTo(200);
        assertThat(journal("10.0.0.1", "/journal/sightings/7/edit", "search", "identify").getStatus()).isEqualTo(200);

        MockHttpServletResponse refusedNew = journal("10.0.0.1", "/journal/sightings/new", "identify");
        assertThat(refusedNew.getStatus()).isEqualTo(303);
        assertThat(refusedNew.getHeader("Location")).isEqualTo("/journal/sightings/new?limit=RATE");
        MockHttpServletResponse refusedEdit = journal("10.0.0.1", "/journal/sightings/7/edit", "identify");
        assertThat(refusedEdit.getHeader("Location")).isEqualTo("/journal/sightings/7/edit?limit=RATE");
        MockHttpServletResponse refusedRetry = send("POST", "10.0.0.1", "/journal/identifications/abc/retry",
                new MockFilterChain());
        assertThat(refusedRetry.getStatus()).isEqualTo(303);
        assertThat(refusedRetry.getHeader("Location")).isEqualTo("/journal/identifications/abc?limit=RATE");
        assertThat(nte.counts().violations(WITHIN_CLIENT_RATE)).hasSize(3);
    }

    @Test
    void journalForm_withoutAnIdentifyRow_isNeverRateLimited() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(journal("10.0.0.1", "/journal/sightings/new", "search").getStatus()).isEqualTo(200);
            assertThat(journal("10.0.0.1", "/journal/sightings/7/edit").getStatus()).isEqualTo(200);
            assertThat(send("POST", "10.0.0.1", "/journal/sightings/7/correct", new MockFilterChain()).getStatus())
                    .isEqualTo(200);
        }

        assertThat(identify("10.0.0.1", "/identify").getStatus()).isEqualTo(200);
        assertThat(nte.counts().violations(WITHIN_CLIENT_RATE)).isEmpty();
    }

    @Test
    void journalAndIdentifyPage_shareOneClientBudget() throws Exception {
        identify("10.0.0.1", "/identify");
        journal("10.0.0.1", "/journal/sightings/new", "identify");

        assertThat(identify("10.0.0.1", "/identify").getStatus()).isEqualTo(303);
    }

    private MockHttpServletResponse journal(String client, String path, String... modes) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.setRemoteAddr(client);
        request.setParameter("participantMode", modes);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    private MockHttpServletResponse identify(String client, String path) throws Exception {
        return send("POST", client, path, new MockFilterChain());
    }

    private MockHttpServletResponse send(String method, String client, String path, MockFilterChain chain)
            throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr(client);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
        return response;
    }

    /** The naturalists named by the usage event log's refusal events, in the order they were recorded. */
    private List<NaturalistName> refusals() {
        return nte.getNamed(UsageEventTestEntitySource.class).entityStream()
                .filter(e -> e.counterName().equals(UsageCounterName.of("identification-refused")))
                .map(UsageEvent::naturalist)
                .toList();
    }
}
