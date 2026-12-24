package com.naturalist.library;

import com.naturalist.ddd.WebAddress;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReferenceSiteCollectionTest {

    private static final ReferenceSiteCollection SITES = ReferenceSiteCollection.of(List.of(
            ReferenceSite.of(ReferenceSiteHost.of("eol.org")),
            ReferenceSite.of(ReferenceSiteHost.of("wikipedia.org"))));

    @ParameterizedTest
    @ValueSource(strings = {
            "https://eol.org",
            "https://eol.org/pages/985049",
            "https://eol.org:443/pages/985049",
            "https://EOL.org/pages/985049",
            "https://eol.org?q=wasp",
            "https://en.wikipedia.org/wiki/Polistes_aurifer"})
    void allows_aPageOfAListedSiteOrItsSubdomain(String address) {
        assertThat(SITES.allows(WebAddress.of(address))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://eol.org/pages/985049",
            "HTTPS://eol.org/pages/985049",
            "https://eol.org.evil.example/pages",
            "https://evileol.org/pages",
            "https://evil.example/eol.org",
            "https://evil.example?eol.org",
            "https://evil.example#.eol.org",
            "https://eol.org@evil.example/pages",
            "https://eol.org:443@evil.example/pages",
            "https://evil.example\\.eol.org",
            "https://evil.example\\@eol.org",
            "https://eol.org:8443/pages",
            "https://\u0435ol.org/pages",
            "javascript:alert(1)//eol.org",
            "not an address",
            ""})
    void allows_nothingElse(String address) {
        assertThat(SITES.allows(WebAddress.of(address))).isFalse();
    }

    @Test
    void allows_noAddress() {
        assertThat(SITES.allows(null)).isFalse();
        assertThat(SITES.allows(WebAddress.of(null))).isFalse();
    }

    @Test
    void allows_nothing_whenNoSiteIsListed() {
        assertThat(ReferenceSiteCollection.empty().allows(WebAddress.of("https://eol.org/pages/985049"))).isFalse();
    }

    @Test
    void allows_nothing_throughAnInvalidSite() {
        ReferenceSiteCollection sites = ReferenceSiteCollection.of(List.of(
                ReferenceSite.of(ReferenceSiteHost.of("example")),
                ReferenceSite.of(ReferenceSiteHost.of(null)),
                ReferenceSite.of(null)));

        assertThat(sites.allows(WebAddress.of("https://evil.example/pages"))).isFalse();
    }
}
