package com.naturalist.textgeneration.anthropic;

import java.util.List;
import java.util.Map;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Level;
import com.naturalist.test.observability.ObserverCounts;
import com.naturalist.resilience.Resilience;
import com.naturalist.secrets.EnvironmentSecretProvider;
import com.naturalist.secrets.MissingSecretException;
import com.naturalist.secrets.SecretName;
import com.naturalist.vision.ToolSchema;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AnthropicTextGenerationServiceTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void constructs_withAResolvableCredential_andNoNetwork() {
        EnvironmentSecretProvider secrets = new EnvironmentSecretProvider(Map.of(
                AnthropicTextGenerationService.CREDENTIAL.environmentVariable(), "not-a-real-secret"));
        assertThat(new AnthropicTextGenerationService(AnthropicTextGenerationConfig.defaults(), secrets, Resilience.noOp())).isNotNull();
    }

    @Test
    void missingCredential_failsConstruction_namingTheSecretAndTheSource() {
        assertThatThrownBy(() -> new AnthropicTextGenerationService(
                AnthropicTextGenerationConfig.defaults(), new EnvironmentSecretProvider(Map.of()), Resilience.noOp()))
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
                AnthropicTextGenerationConfig.defaults(), secrets, Resilience.noOp());
        ToolSchema tool = new ToolSchema("describe", "Describe.", "{\"type\":\"object\",\"properties\":{}}");
        assertThatThrownBy(() -> service.generate(null, "System.", "User."))
                .isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> service.generate(tool, " ", "User."))
                .isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> service.generate(tool, "System.", null))
                .isInstanceOf(InvariantViolationException.class);

        for (String name : List.of("tool", "systemPrompt", "userPrompt")) {
            assertThat(counts.violations("AnthropicTextGenerationService.generate." + name))
                    .as(name)
                    .filteredOn(r -> "argument".equals(r.kind()) && Level.ERROR.tagValue().equals(r.level()))
                    .hasSize(1);
        }
    }
}
