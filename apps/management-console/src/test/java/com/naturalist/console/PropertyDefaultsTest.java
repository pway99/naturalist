package com.naturalist.console;

import com.naturalist.console.account.AccountProperties;
import com.naturalist.console.email.EmailProperties;
import com.naturalist.console.images.ImageStoreProperties;
import com.naturalist.console.metrics.MetricsProperties;
import com.naturalist.console.secrets.SecretsProperties;
import com.naturalist.test.observability.ObserverCount;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.URI;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** An unset optional setting takes its default and is counted at INFO; a setting that is given is kept. */
class PropertyDefaultsTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  "})
    void unset_takesTheDefault_countedAtInfo(String unset) {
        assertThat(new AccountProperties(unset).grantPolicy()).isEqualTo("self-serve");
        assertThat(new EmailProperties(unset, unset, true))
                .isEqualTo(new EmailProperties("no-reply@naturalist.local", "http://localhost:8080", true));
        assertThat(new ImageStoreProperties(unset).root()).isEqualTo("data/images");
        assertThat(new SecretsProperties(unset, null).source()).isEqualTo("environment");

        assertThat(counts.violations()).extracting(ObserverCount::level).hasSize(5).containsOnly("info");
    }

    @Test
    void metricsUnset_takesTheDefaults_countedAtInfo() {
        assertThat(new MetricsProperties(null, null))
                .isEqualTo(new MetricsProperties(URI.create("http://localhost:9090"), Duration.ofSeconds(2)));

        assertThat(counts.violations()).extracting(ObserverCount::level).hasSize(2).containsOnly("info");
    }

    @Test
    void given_isKept_andCountsNothing() {
        assertThat(new AccountProperties("request").grantPolicy()).isEqualTo("request");
        assertThat(new EmailProperties("a@example.com", "https://naturalist.example/", false).publicUrl())
                .isEqualTo("https://naturalist.example");
        assertThat(new ImageStoreProperties("/photos").root()).isEqualTo("/photos");
        assertThat(new SecretsProperties(" File ", "/run/secrets").source()).isEqualTo("file");

        assertThat(counts.violations()).isEmpty();
    }
}
