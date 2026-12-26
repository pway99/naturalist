package com.naturalist.secrets;

import java.util.Map;

import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import com.naturalist.exception.InvariantViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EnvironmentSecretProviderTest {

    private static final SecretName SECRET = SecretName.of("example-secret");

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();

    @BeforeEach
    void bindMeters() {
        Metrics.addRegistry(meters);
    }

    @AfterEach
    void unbindMeters() {
        Metrics.removeRegistry(meters);
    }

    @Test
    void present_isResolvedFromTheUpperSnakeVariable() {
        EnvironmentSecretProvider provider = new EnvironmentSecretProvider(Map.of("EXAMPLE_SECRET", "not-a-real-secret"));
        assertThat(provider.lookup(SECRET)).contains(Secret.of("not-a-real-secret"));
        assertThat(provider.require(SECRET).fingerprint()).isEqualTo("ed24bc0b");
    }

    @Test
    void absent_isEmpty() {
        assertThat(new EnvironmentSecretProvider(Map.of()).lookup(SECRET)).isEmpty();
    }

    @Test
    void blank_isTreatedAsAbsent() {
        assertThat(new EnvironmentSecretProvider(Map.of("EXAMPLE_SECRET", "  ")).lookup(SECRET)).isEmpty();
    }

    @Test
    void require_onAbsent_namesTheSecretAndTheSource() {
        assertThatThrownBy(() -> new EnvironmentSecretProvider(Map.of()).require(SECRET))
                .isInstanceOf(MissingSecretException.class)
                .hasMessage("secret 'example-secret' not found in source 'environment'")
                .satisfies(e -> {
                    assertThat(((MissingSecretException) e).name()).isEqualTo(SECRET);
                    assertThat(((MissingSecretException) e).source()).isEqualTo("environment");
                });
        assertThat(meters.get("naturalist.invariant.check")
                .tag("name", "EnvironmentSecretProvider.require.present")
                .tag("level", "error")
                .counter().count()).isEqualTo(1);
    }

    @Test
    void source_isEnvironment() {
        assertThat(new EnvironmentSecretProvider(Map.of()).source()).isEqualTo("environment");
    }

    @Test
    void nullArguments_areRefused() {
        assertThatThrownBy(() -> new EnvironmentSecretProvider(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("[EnvironmentSecretProvider.constructor.environment]");
        EnvironmentSecretProvider provider = new EnvironmentSecretProvider(Map.of());
        assertThatThrownBy(() -> provider.lookup(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("[EnvironmentSecretProvider.lookup.name]");
        assertThatThrownBy(() -> provider.require(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("[EnvironmentSecretProvider.require.name]");
    }
}
