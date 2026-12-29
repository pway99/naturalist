package com.naturalist.vision.anthropic;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.util.List;
import java.util.Map;

import com.anthropic.models.messages.TextBlockParam;
import com.anthropic.models.messages.MessageParam;
import com.anthropic.models.messages.Tool;
import com.anthropic.models.messages.ToolUseBlock;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Level;
import com.naturalist.test.observability.ObserverCounts;
import com.naturalist.resilience.Resilience;
import com.naturalist.secrets.EnvironmentSecretProvider;
import com.naturalist.secrets.MissingSecretException;
import com.naturalist.secrets.SecretName;
import com.naturalist.secrets.SecretProvider;
import com.naturalist.vision.Image;
import com.naturalist.vision.ToolSchema;
import com.naturalist.vision.UnreadableImageException;
import com.naturalist.vision.VisionExchange;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AnthropicVisionServiceTest {

    private static final ToolSchema TOOL = new ToolSchema("propose", "Propose.",
            "{\"type\":\"object\",\"properties\":{}}");

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static SecretProvider withCredential() {
        return new EnvironmentSecretProvider(Map.of(
                AnthropicVisionService.CREDENTIAL.environmentVariable(), "not-a-real-secret"));
    }

    @Test
    void constructs_withAResolvableCredential_andNoNetwork() {
        AnthropicVisionService service = new AnthropicVisionService(withCredential(), Resilience.noOp());
        assertThat(service).isNotNull();
    }

    @Test
    void missingCredential_failsConstruction_namingTheSecretAndTheSource() {
        assertThatThrownBy(() -> new AnthropicVisionService(
                new EnvironmentSecretProvider(Map.of()), Resilience.noOp()))
                .isInstanceOf(MissingSecretException.class)
                .hasMessageContaining(AnthropicVisionService.CREDENTIAL.value())
                .hasMessageContaining("environment");
    }

    @Test
    void credentialName_isTheSharedContractName() {
        assertThat(AnthropicVisionService.CREDENTIAL).isEqualTo(SecretName.of("model-credential"));
    }

    @Test
    void buildTool_mapsNameDescriptionPropertiesAndRequired() {
        Tool tool = AnthropicVisionService.buildTool(new ToolSchema("propose", "Propose.",
                """
                        {"type":"object","required":["name"],"properties":{"name":{"type":"string"}}}
                        """));
        assertThat(tool.name()).isEqualTo("propose");
        assertThat(tool.description()).contains("Propose.");
        assertThat(tool.inputSchema().required()).contains(List.of("name"));
        assertThat(tool.inputSchema().properties()).isPresent();
    }

    @Test
    void userMessage_sendsTheCallersWordsAlone() {
        MessageParam message = AnthropicVisionService.userMessage(
                new Image(new byte[]{1}, "image/png"), "Read the soil report.");

        assertThat(message.content().asContentBlockParams()).hasSize(2);
        assertThat(message.content().asContentBlockParams().getFirst().isImage()).isTrue();
        assertThat(message.content().asContentBlockParams().getLast().asText().text()).isEqualTo("Read the soil report.");
    }

    private static Image image(byte[] bytes) {
        return new Image(bytes, "image/jpeg");
    }

    @Test
    void identify_refusesAMissingImageAndBlankPrompt_beforeAnyModelCall() {
        AnthropicVisionService service = new AnthropicVisionService(withCredential(), Resilience.noOp());
        assertThatThrownBy(() -> service.identify(null, TOOL, "Identify.", "Identify this."))
                .isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> service.identify(image(new byte[]{1}), TOOL, " ", "Identify this."))
                .isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> service.identify(image(new byte[]{1}), null, "Identify.", "Identify this."))
                .isInstanceOf(InvariantViolationException.class);

        assertThatThrownBy(() -> service.identify(image(new byte[]{1}), TOOL, "Identify.", " "))
                .isInstanceOf(InvariantViolationException.class);

        for (String name : List.of("image", "systemPrompt", "tool", "userPrompt")) {
            assertThat(counts.violations("AnthropicVisionService.identify." + name))
                    .as(name)
                    .filteredOn(r -> "argument".equals(r.kind()) && Level.ERROR.tagValue().equals(r.level()))
                    .hasSize(1);
        }
    }

    /**
     * Bytes the decoder rejects never reach the model: {@code fit} counts the failed decode and
     * refuses, before any request is built.
     */
    @Test
    void identify_refusesAnUndecodableImage_countedAsAWrappedDecode() {
        AnthropicVisionService service = new AnthropicVisionService(withCredential(), Resilience.noOp());
        byte[] broken = new byte[64];
        broken[0] = (byte) 0xFF;
        broken[1] = (byte) 0xD8;
        broken[2] = (byte) 0xFF;
        assertThatThrownBy(() -> service.identify(image(broken), TOOL, "Identify.", "Identify this."))
                .isExactlyInstanceOf(UnreadableImageException.class)
                .hasCauseInstanceOf(IOException.class);

        assertThat(counts.checks("ImageDownscaler.fit.imageDecode"))
                .as("decode failure count")
                .filteredOn(r -> "caught".equals(r.kind())
                        && "wrapped".equals(r.handling())
                        && Level.ERROR.tagValue().equals(r.level()))
                .hasSize(1);
    }

    @Test
    void respond_refusesABlankToolResultAndAMissingTool_beforeAnyModelCall() throws ReflectiveOperationException {
        AnthropicVisionService service = new AnthropicVisionService(withCredential(), Resilience.noOp());
        VisionExchange exchange = exchange(service);
        assertThatThrownBy(() -> exchange.respond(" ", TOOL))
                .isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> exchange.respond("{}", null))
                .isInstanceOf(InvariantViolationException.class);

        for (String name : List.of("toolResultJson", "nextTool")) {
            assertThat(counts.violations("AnthropicVisionService.respond." + name))
                    .as(name)
                    .filteredOn(r -> "argument".equals(r.kind()) && Level.ERROR.tagValue().equals(r.level()))
                    .hasSize(1);
        }
    }

    /**
     * An exchange with no conversation behind it: the exchange is private to the service and only
     * a model reply builds one, so the test reaches its constructor reflectively. Its arguments
     * check runs before it reads any of its fields.
     */
    private static VisionExchange exchange(AnthropicVisionService service) throws ReflectiveOperationException {
        Class<?> type = Class.forName(AnthropicVisionService.class.getName() + "$AnthropicVisionExchange");
        Constructor<?> constructor = type.getDeclaredConstructor(
                AnthropicVisionService.class, List.class, TextBlockParam.class, ToolUseBlock.class);
        constructor.setAccessible(true);
        return (VisionExchange) constructor.newInstance(service, List.of(), null, null);
    }

    @Test
    void buildTool_withoutASchema_isRefused_notCountedAsUnreadableJson() {
        assertThatThrownBy(() -> AnthropicVisionService.buildTool(null)).isInstanceOf(InvariantViolationException.class);

        assertThat(counts.violations("AnthropicVisionService.buildTool.schema")).hasSize(1);
        assertThat(counts.violations("AnthropicVisionService.buildTool.jsonParse")).isEmpty();
    }

    @Test
    void userMessage_withoutAnImageOrWords_isRefused() {
        assertThatThrownBy(() -> AnthropicVisionService.userMessage(null, " "))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(counts.violations("AnthropicVisionService.userMessage.image")).hasSize(1);
        assertThat(counts.violations("AnthropicVisionService.userMessage.userPrompt")).hasSize(1);
    }
}
