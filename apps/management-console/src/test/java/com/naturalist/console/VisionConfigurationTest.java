package com.naturalist.console;

import com.naturalist.test.observability.ObserverCounts;
import java.util.Map;

import com.naturalist.resilience.Resilience;
import com.naturalist.secrets.EnvironmentSecretProvider;
import com.naturalist.secrets.MissingSecretException;
import com.naturalist.secrets.SecretProvider;
import com.naturalist.textgeneration.NoOpTextGenerationService;
import com.naturalist.textgeneration.TextGenerationService;
import com.naturalist.textgeneration.anthropic.AnthropicTextGenerationService;
import com.naturalist.vision.NoOpVisionService;
import com.naturalist.vision.VisionService;
import com.naturalist.vision.anthropic.AnthropicVisionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The vision provider is chosen by property, never by what the environment happens to hold,
 * as is the text generator, and an unresolvable credential refuses boot. No Spring context.
 */
class VisionConfigurationTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private final VisionConfiguration configuration = new VisionConfiguration();

    @Test
    void none_wiresTheNoOp_andIsObservedAsAStandingViolation() {
        VisionService service = configuration.visionService(new VisionProperties("none"), noSecrets(), Resilience.noOp());
        assertThat(service).isInstanceOf(NoOpVisionService.class);
        assertThat(counts.violations("VisionConfiguration.visionService.provider")).hasSize(1);
    }

    @Test
    void none_ignoresACredentialThatIsPresent() {
        VisionService service = configuration.visionService(new VisionProperties("none"), withCredential(), Resilience.noOp());
        assertThat(service).isInstanceOf(NoOpVisionService.class);
    }

    @Test
    void anthropic_withAResolvableCredential_wiresTheAdapter() {
        VisionService service = configuration.visionService(new VisionProperties("anthropic"), withCredential(), Resilience.noOp());
        assertThat(service).isInstanceOf(AnthropicVisionService.class);
        assertThat(counts.violations("VisionConfiguration.visionService.provider")).isEmpty();
    }

    @Test
    void anthropic_withNoCredential_refusesToBoot_namingPropertySecretAndSource() {
        assertThatThrownBy(() -> configuration.visionService(
                new VisionProperties("anthropic"), noSecrets(), Resilience.noOp()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("naturalist.vision.provider")
                .hasMessageContaining("model-credential")
                .hasMessageContaining("environment")
                .hasCauseInstanceOf(MissingSecretException.class);
    }

    @Test
    void textGeneration_none_wiresTheNoOp_andIsObservedAsAStandingViolation() {
        TextGenerationService service = configuration.textGenerationService(new VisionProperties("none"), withCredential(), Resilience.noOp());
        assertThat(service).isInstanceOf(NoOpTextGenerationService.class);
        assertThat(counts.violations("VisionConfiguration.textGenerationService.provider")).hasSize(1);
    }

    @Test
    void textGeneration_anthropic_withAResolvableCredential_wiresTheAdapter() {
        TextGenerationService service = configuration.textGenerationService(new VisionProperties("anthropic"), withCredential(), Resilience.noOp());
        assertThat(service).isInstanceOf(AnthropicTextGenerationService.class);
        assertThat(counts.violations("VisionConfiguration.textGenerationService.provider")).isEmpty();
    }

    @Test
    void textGeneration_anthropic_withNoCredential_refusesToBoot_namingPropertySecretAndSource() {
        assertThatThrownBy(() -> configuration.textGenerationService(new VisionProperties("anthropic"), noSecrets(), Resilience.noOp()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("naturalist.vision.provider")
                .hasMessageContaining("model-credential")
                .hasMessageContaining("environment")
                .hasCauseInstanceOf(MissingSecretException.class);
    }

    private static SecretProvider noSecrets() {
        return new EnvironmentSecretProvider(Map.of());
    }

    private static SecretProvider withCredential() {
        return new EnvironmentSecretProvider(Map.of("MODEL_CREDENTIAL", "not-a-real-secret"));
    }
}
