package com.naturalist.textgeneration.anthropic;

import java.util.List;
import java.util.Map;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Level;
import com.naturalist.secrets.EnvironmentSecretProvider;
import com.naturalist.secrets.MissingSecretException;
import com.naturalist.secrets.SecretName;
import com.naturalist.vision.ToolSchema;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AnthropicTextGenerationServiceTest {

    @Test
    void constructs_withAResolvableCredential_andNoNetwork() {
        EnvironmentSecretProvider secrets = new EnvironmentSecretProvider(Map.of(
                AnthropicTextGenerationService.CREDENTIAL.environmentVariable(), "not-a-real-secret"));
        assertThat(new AnthropicTextGenerationService(AnthropicTextGenerationConfig.defaults(), secrets)).isNotNull();
    }

    @Test
    void missingCredential_failsConstruction_namingTheSecretAndTheSource() {
        assertThatThrownBy(() -> new AnthropicTextGenerationService(
                AnthropicTextGenerationConfig.defaults(), new EnvironmentSecretProvider(Map.of())))
                .isInstanceOf(MissingSecretException.class)
                .hasMessageContaining(AnthropicTextGenerationService.CREDENTIAL.value())
                .hasMessageContaining("environment");
    }

    @Test
    void credentialName_isTheSharedContractName() {
        assertThat(AnthropicTextGenerationService.CREDENTIAL).isEqualTo(SecretName.of("model-credential"));
    }

    @Test
    void generate_refusesAMissingToolAndBlankPrompts_beforeAnyModelCall() {
        EnvironmentSecretProvider secrets = new EnvironmentSecretProvider(Map.of(
                AnthropicTextGenerationService.CREDENTIAL.environmentVariable(), "not-a-real-secret"));
        AnthropicTextGenerationService service = new AnthropicTextGenerationService(
                AnthropicTextGenerationConfig.defaults(), secrets);
        ToolSchema tool = new ToolSchema("describe", "Describe.", "{\"type\":\"object\",\"properties\":{}}");
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            assertThatThrownBy(() -> service.generate(null, "System.", "User."))
                    .isInstanceOf(InvariantViolationException.class);
            assertThatThrownBy(() -> service.generate(tool, " ", "User."))
                    .isInstanceOf(InvariantViolationException.class);
            assertThatThrownBy(() -> service.generate(tool, "System.", null))
                    .isInstanceOf(InvariantViolationException.class);
        } finally {
            Metrics.removeRegistry(meters);
        }

        for (String name : List.of("tool", "systemPrompt", "userPrompt")) {
            Counter counter = meters.find("naturalist.invariant.check")
                    .tag("name", "AnthropicTextGenerationService.generate." + name)
                    .tag("kind", "argument")
                    .tag("level", Level.ERROR.tagValue())
                    .tag("outcome", "violated")
                    .counter();
            assertThat(counter).as(name).isNotNull();
            assertThat(counter.count()).as(name).isEqualTo(1.0);
        }
    }
}
