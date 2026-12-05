package com.naturalist.console.challenge;

import com.naturalist.challenge.ChallengeVerifier;
import com.naturalist.challenge.LogOnlyChallengeVerifier;
import com.naturalist.challenge.turnstile.TurnstileChallengeVerifier;
import com.naturalist.test.observability.ObserverCounts;
import com.naturalist.resilience.Resilience;
import com.naturalist.secrets.EnvironmentSecretProvider;
import com.naturalist.secrets.SecretProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The verifier choice fails closed (ADR-027 D6). No Spring context: the configuration method is
 * called directly, so the question is only which verifier comes back, or whether boot is refused,
 * and what is observed.
 */
class ChallengeConfigurationTest {

    private static final SecretProvider NO_SECRET = new EnvironmentSecretProvider(Map.of());
    private static final SecretProvider WITH_SECRET =
            new EnvironmentSecretProvider(Map.of("CHALLENGE_CREDENTIAL", "not-a-real-secret"));

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private final ChallengeConfiguration configuration = new ChallengeConfiguration();

    @Test
    void neitherSecretNorFlag_refusesToBoot_namingBothRemedies_andIsObserved() {
        assertThatThrownBy(() -> configuration.challengeVerifier(NO_SECRET, properties("", false), Resilience.noOp()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("challenge-credential")
                .hasMessageContaining("naturalist.challenge.log-only=true");

        assertThat(counts.violations("ChallengeConfiguration.challengeVerifier.secretConfigured")).hasSize(1);
        assertThat(counts.violations("ChallengeConfiguration.challengeVerifier.turnstile")).hasSize(1);
    }

    @Test
    void flagOnly_wiresTheLogOnlyVerifier_andKeepsTheTurnstileViolationVisible() {
        ChallengeVerifier verifier = configuration.challengeVerifier(NO_SECRET, properties("", true), Resilience.noOp());

        assertThat(verifier).isInstanceOf(LogOnlyChallengeVerifier.class);
        assertThat(counts.violations("ChallengeConfiguration.challengeVerifier.secretConfigured")).isEmpty();
        assertThat(counts.violations("ChallengeConfiguration.challengeVerifier.turnstile")).hasSize(1);
    }

    @Test
    void secretPresent_wiresTurnstile_regardlessOfTheFlag() {
        ChallengeVerifier verifier =
                configuration.challengeVerifier(WITH_SECRET, properties("a-site-key", true), Resilience.noOp());

        assertThat(verifier).isInstanceOf(TurnstileChallengeVerifier.class);
        assertThat(counts.violations("ChallengeConfiguration.challengeVerifier.secretConfigured")).isEmpty();
        assertThat(counts.violations("ChallengeConfiguration.challengeVerifier.turnstile")).isEmpty();
        assertThat(counts.violations("ChallengeConfiguration.challengeVerifier.siteKeyConfigured")).isEmpty();
    }

    /** A live verifier with no widget would refuse every sign-up: every submission arrives tokenless. */
    @Test
    void secretWithoutSiteKey_refusesToBoot_andIsObserved() {
        assertThatThrownBy(() -> configuration.challengeVerifier(WITH_SECRET, properties(" ", false), Resilience.noOp()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("naturalist.challenge.site-key");

        assertThat(counts.violations("ChallengeConfiguration.challengeVerifier.siteKeyConfigured")).hasSize(1);
    }

    private static ChallengeProperties properties(String siteKey, boolean logOnly) {
        return new ChallengeProperties(siteKey, "backyardnaturalist.app", logOnly);
    }
}
