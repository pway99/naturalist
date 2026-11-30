package com.naturalist.vision.anthropic;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.util.List;
import java.util.Map;

import com.anthropic.models.messages.TextBlockParam;
import com.anthropic.models.messages.Tool;
import com.anthropic.models.messages.ToolUseBlock;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Level;
import com.naturalist.resilience.Resilience;
import com.naturalist.secrets.EnvironmentSecretProvider;
import com.naturalist.secrets.MissingSecretException;
import com.naturalist.secrets.SecretName;
import com.naturalist.secrets.SecretProvider;
import com.naturalist.vision.Image;
import com.naturalist.vision.ImageMetadata;
import com.naturalist.vision.ToolSchema;
import com.naturalist.vision.UnreadableImageException;
import com.naturalist.vision.VisionExchange;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AnthropicVisionServiceTest {

    private static SecretProvider withCredential() {
        return new EnvironmentSecretProvider(Map.of(
                AnthropicVisionService.CREDENTIAL.environmentVariable(), "not-a-real-secret"));
    }

    @Test
    void constructs_withAResolvableCredential_andNoNetwork() {
        AnthropicVisionService service = new AnthropicVisionService(AnthropicVisionConfig.defaults(), withCredential(), Resilience.noOp());
        assertThat(service).isNotNull();
    }

    @Test
    void missingCredential_failsConstruction_namingTheSecretAndTheSource() {
        assertThatThrownBy(() -> new AnthropicVisionService(
                AnthropicVisionConfig.defaults(), new EnvironmentSecretProvider(Map.of()), Resilience.noOp()))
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

    private static final ToolSchema TOOL = new ToolSchema("propose", "Propose.",
            "{\"type\":\"object\",\"properties\":{}}");

    private static Image image(byte[] bytes) {
        return new Image(bytes, "image/jpeg", new ImageMetadata(null, null));
    }

    /** The violated count of {@code name} on the check meter, or null when nothing was counted. */
    private static Counter countWhile(SimpleMeterRegistry meters, String name, String kind, String level) {
        return meters.find("naturalist.invariant.check")
                .tag("name", name)
                .tag("kind", kind)
                .tag("level", level)
                .tag("outcome", "violated")
                .counter();
    }

    @Test
    void identify_refusesAMissingImageAndBlankPrompt_beforeAnyModelCall() {
        AnthropicVisionService service = new AnthropicVisionService(AnthropicVisionConfig.defaults(), withCredential(), Resilience.noOp());
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            assertThatThrownBy(() -> service.identify(null, TOOL, "Identify."))
                    .isInstanceOf(InvariantViolationException.class);
            assertThatThrownBy(() -> service.identify(image(new byte[]{1}), TOOL, " "))
                    .isInstanceOf(InvariantViolationException.class);
            assertThatThrownBy(() -> service.identify(image(new byte[]{1}), null, "Identify."))
                    .isInstanceOf(InvariantViolationException.class);
        } finally {
            Metrics.removeRegistry(meters);
        }

        for (String name : List.of("image", "systemPrompt", "tool")) {
            Counter counter = countWhile(meters, "AnthropicVisionService.identify." + name, "argument", Level.ERROR.tagValue());
            assertThat(counter).as(name).isNotNull();
            assertThat(counter.count()).as(name).isEqualTo(1.0);
        }
    }

    /**
     * Bytes the decoder rejects never reach the model: {@code fit} counts the failed decode and
     * refuses, before any request is built.
     */
    @Test
    void identify_refusesAnUndecodableImage_countedAsAWrappedDecode() {
        AnthropicVisionService service = new AnthropicVisionService(AnthropicVisionConfig.defaults(), withCredential(), Resilience.noOp());
        byte[] broken = new byte[64];
        broken[0] = (byte) 0xFF;
        broken[1] = (byte) 0xD8;
        broken[2] = (byte) 0xFF;
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            assertThatThrownBy(() -> service.identify(image(broken), TOOL, "Identify."))
                    .isExactlyInstanceOf(UnreadableImageException.class)
                    .hasCauseInstanceOf(IOException.class);
        } finally {
            Metrics.removeRegistry(meters);
        }

        Counter decode = meters.find("naturalist.invariant.check")
                .tag("name", "ImageDownscaler.fit.imageDecode")
                .tag("kind", "caught")
                .tag("handling", "wrapped")
                .tag("level", Level.ERROR.tagValue())
                .counter();
        assertThat(decode).as("decode failure count").isNotNull();
        assertThat(decode.count()).as("decode failure count").isEqualTo(1.0);
    }

    @Test
    void respond_refusesABlankToolResultAndAMissingTool_beforeAnyModelCall() throws ReflectiveOperationException {
        AnthropicVisionService service = new AnthropicVisionService(AnthropicVisionConfig.defaults(), withCredential(), Resilience.noOp());
        VisionExchange exchange = exchange(service);
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            assertThatThrownBy(() -> exchange.respond(" ", TOOL))
                    .isInstanceOf(InvariantViolationException.class);
            assertThatThrownBy(() -> exchange.respond("{}", null))
                    .isInstanceOf(InvariantViolationException.class);
        } finally {
            Metrics.removeRegistry(meters);
        }

        for (String name : List.of("toolResultJson", "nextTool")) {
            Counter counter = countWhile(meters, "AnthropicVisionService.respond." + name, "argument", Level.ERROR.tagValue());
            assertThat(counter).as(name).isNotNull();
            assertThat(counter.count()).as(name).isEqualTo(1.0);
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
}
