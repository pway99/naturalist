package com.naturalist.library;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class ReferenceSiteHostTest {

    @Test
    void of_stripsAndLowersTheCase() {
        assertThat(ReferenceSiteHost.of(" EOL.org ")).isEqualTo(new ReferenceSiteHost("eol.org"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"eol.org", "en.wikipedia.org", "a-b.example", "xn--bcher-kva.example", "site.xn--p1ai"})
    void aHostName_isValid(String host) {
        assertThat(ReferenceSiteHost.of(host).isValid()).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"org", "localhost", "*.eol.org", ".eol.org", "eol.org.", "eol..org", "-eol.org", "eol-.org",
            "https://eol.org", "eol.org/pages", "eol.org:443", "user@eol.org", "127.0.0.1", "[::1]", "eol org"})
    void anythingElse_isNot(String host) {
        assertThat(ReferenceSiteHost.of(host).isValid()).isFalse();
    }

    @Test
    void aHostLongerThanDnsAllows_isNot() {
        assertThat(ReferenceSiteHost.of("a.".repeat(125) + "org").isValid()).isTrue();
        assertThat(ReferenceSiteHost.of("a.".repeat(126) + "org").isValid()).isFalse();
    }
}
