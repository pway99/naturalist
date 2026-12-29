package com.naturalist.vision.anthropic;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.Base64ImageSource;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.ImageBlockParam;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.MessageParam;
import com.anthropic.models.messages.TextBlockParam;
import com.anthropic.models.messages.Tool;
import com.anthropic.models.messages.ToolChoice;
import com.anthropic.models.messages.ToolChoiceTool;
import com.anthropic.models.messages.ToolResultBlockParam;
import com.anthropic.models.messages.ToolUseBlock;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.Resilient;
import com.naturalist.secrets.Secret;
import com.naturalist.secrets.SecretName;
import com.naturalist.secrets.SecretProvider;
import com.naturalist.vision.Image;
import com.naturalist.vision.ToolResult;
import com.naturalist.vision.ToolSchema;
import com.naturalist.vision.VisionExchange;
import com.naturalist.vision.VisionService;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Anthropic Java SDK implementation of {@link VisionService}.
 *
 * <p>Uses tool use to return structured identification data. Prompt caching is enabled:
 * the system prompt block is marked with {@code cache_control: ephemeral} so that the
 * fixed prompt prefix is cached across calls and only the image bytes vary per request.
 *
 * <p>The credential is the {@link #CREDENTIAL} secret, supplied by the kernel
 * {@link SecretProvider} and resolved once at construction. It is never read from the
 * process environment, nor through the SDK's own environment lookup (ADR-028).
 * Construction fails with {@code MissingSecretException} when the source lacks it.
 *
 * <h2>Image bound</h2>
 * Before encoding, the image passes through {@link ImageDownscaler#fit}: a decodable image
 * larger than {@value ImageDownscaler#MAX_EDGE}&nbsp;px on its longest edge is sent as a JPEG
 * at that edge, and the media type sent is the one that describes the bytes actually sent.
 * Bytes no reader recognises, a header declaring more than {@value ImageDownscaler#MAX_PIXELS}
 * pixels and bytes the decoder rejects are counted and refused there with an
 * {@link com.naturalist.vision.UnreadableImageException}, before any request is built.
 *
 * <h2>Resilience</h2>
 * The HTTP call is bounded by the {@value #STRATEGY} timeout, applied through the
 * {@link Resilience} facade. Only {@code client.messages().create(...)} is wrapped —
 * base64 encoding, tool-schema construction, and response parsing stay on the calling
 * thread, so the adapter's worker-thread hop covers the network call and nothing else.
 *
 * <p>The {@value #STRATEGY} rate limit is enforced by the caller
 * (the shared identification pipeline, {@code IdentificationCommandImpl}), one permit per identification, before this
 * service is ever invoked — not here, and not per vision turn. This adapter no longer
 * wraps the call in a rate limiter.
 */
@Resilient(name = AnthropicVisionService.STRATEGY)
public class AnthropicVisionService implements VisionService {

    static final String STRATEGY = "vision.identification";

    /** The one secret this adapter resolves, at construction (ADR-028). */
    static final SecretName CREDENTIAL = SecretName.of("model-credential");

    private static final Observer observer = Observer.forClass(AnthropicVisionService.class);

    private static final String MODEL = "claude-sonnet-4-6";
    private static final int MAX_TOKENS = 4096;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AnthropicClient client;
    private final Resilience resilience;

    public AnthropicVisionService(SecretProvider secrets, Resilience resilience) {
        this.resilience = resilience;
        Secret credential = secrets.require(CREDENTIAL);
        this.client = AnthropicOkHttpClient.builder().apiKey(credential.value()).build();
    }

    @Override
    public VisionExchange identify(Image image, ToolSchema tool, String systemPrompt, String userPrompt) {
        observer.arguments("identify", i -> i
                .valueObject(image, "image")
                .valueObject(tool, "tool")
                .notBlank(systemPrompt, "systemPrompt")
                .notBlank(userPrompt, "userPrompt"))
                .throwWhenInvalid();

        // Fit the image within the vendor's longest edge, then send it beside the caller's words
        MessageParam userMessage = userMessage(ImageDownscaler.fit(image.bytes(), image.mediaType()), userPrompt);

        // Build the system prompt block with cache_control for prompt caching.
        //    The system prompt and tool schema are cache-stable across calls;
        //    only the image varies, so caching the system prefix reduces cost on
        //    repeated identifications.
        TextBlockParam systemBlock = TextBlockParam.builder()
                .text(systemPrompt)
                .cacheControl(CacheControlEphemeral.builder().build())
                .build();

        return issueRequest(List.of(userMessage), tool, systemBlock);
    }

    /**
     * Issues one turn: forces {@code tool}, sends {@code messages} (with the cached
     * {@code systemBlock}), and wraps the outcome in a {@link VisionExchange} that can
     * continue the conversation. Only {@code client.messages().create(...)} is bounded
     * by the resilience timeout; block extraction stays on the calling thread.
     */
    private VisionExchange issueRequest(
            List<MessageParam> messages, ToolSchema tool, TextBlockParam systemBlock) {

        Tool toolDef = buildTool(tool);

        MessageCreateParams params = MessageCreateParams.builder()
                .model(MODEL)
                .maxTokens(MAX_TOKENS)
                .systemOfTextBlockParams(List.of(systemBlock))
                .messages(messages)
                .addTool(toolDef)
                .toolChoice(ToolChoice.ofTool(
                        ToolChoiceTool.builder()
                                .name(tool.name())
                                .build()))
                .build();

        Message message = resilience.timeout(STRATEGY).execute(() -> client.messages().create(params));

        // A reply with no tool_use block is the vendor misbehaving, not bad input (J3).
        Optional<ToolUseBlock> toolUse = message.content().stream()
                .flatMap(block -> block.toolUse().stream())
                .findFirst();
        observer.state("issueRequest", i -> i.isPresent(toolUse, "replyHasToolUse")).throwWhenInvalid();
        ToolUseBlock toolUseBlock = toolUse.orElseThrow();

        return new AnthropicVisionExchange(messages, systemBlock, toolUseBlock);
    }

    /**
     * A tool-use conversation over the accumulated {@link MessageParam} list and the
     * latest assistant {@link ToolUseBlock}. {@link #respond} appends the assistant
     * tool_use and the user tool_result (keyed by the tool_use id) and re-issues the
     * request, threading the growing message list into the next exchange.
     */
    private final class AnthropicVisionExchange implements VisionExchange {

        private final List<MessageParam> messages;
        private final TextBlockParam systemBlock;
        private final ToolUseBlock block;

        private AnthropicVisionExchange(
                List<MessageParam> messages, TextBlockParam systemBlock, ToolUseBlock block) {
            this.messages = messages;
            this.systemBlock = systemBlock;
            this.block = block;
        }

        @Override
        public ToolResult result() {
            return new ToolResult(block.name(), serializeInput(block));
        }

        @Override
        public VisionExchange respond(String toolResultJson, ToolSchema nextTool) {
            observer.arguments("respond", i -> i
                    .notBlank(toolResultJson, "toolResultJson")
                    .valueObject(nextTool, "nextTool"))
                    .throwWhenInvalid();
            // Replay the assistant's tool_use, then answer it with the user's tool_result.
            // Only the tool_use block is replayed (no sibling text): forced toolChoice
            // always yields a lone tool_use block, so nothing is lost -- revisit if
            // toolChoice ever becomes non-forced.
            MessageParam assistantMessage = MessageParam.ofAssistantOfContentBlockParams(
                    List.of(ContentBlockParam.ofToolUse(block.toParam())));
            ToolResultBlockParam toolResultBlock = ToolResultBlockParam.builder()
                    .toolUseId(block.id())
                    .content(toolResultJson)
                    .build();
            MessageParam userMessage = MessageParam.ofUserOfContentBlockParams(
                    List.of(ContentBlockParam.ofToolResult(toolResultBlock)));

            ArrayList<MessageParam> extended = new ArrayList<MessageParam>(messages);
            extended.add(assistantMessage);
            extended.add(userMessage);

            return issueRequest(List.copyOf(extended), nextTool, systemBlock);
        }
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    /** The first turn's message: the image, then the caller's words with none of ours. */
    static MessageParam userMessage(Image image, String userPrompt) {
        observer.arguments("userMessage", i -> i
                .valueObject(image, "image")
                .notBlank(userPrompt, "userPrompt"))
                .throwWhenInvalid();
        ContentBlockParam imageBlock = ContentBlockParam.ofImage(
                ImageBlockParam.builder()
                        .source(Base64ImageSource.builder()
                                .data(Base64.getEncoder().encodeToString(image.bytes()))
                                .mediaType(resolveMediaType(image.mediaType()))
                                .build())
                        .build());
        ContentBlockParam textBlock = ContentBlockParam.ofText(
                TextBlockParam.builder()
                        .text(userPrompt)
                        .build());
        return MessageParam.ofUserOfContentBlockParams(List.of(imageBlock, textBlock));
    }

    private static Base64ImageSource.MediaType resolveMediaType(String mediaType) {
        return switch (mediaType.toLowerCase()) {
            case "image/png" -> Base64ImageSource.MediaType.IMAGE_PNG;
            case "image/gif" -> Base64ImageSource.MediaType.IMAGE_GIF;
            case "image/webp" -> Base64ImageSource.MediaType.IMAGE_WEBP;
            default -> Base64ImageSource.MediaType.IMAGE_JPEG;
        };
    }

    /**
     * Converts a {@link ToolSchema} into an Anthropic SDK {@link Tool}.
     *
     * <p>The {@code parametersJson} is a JSON object string such as:
     * {@code {"type":"object","properties":{...},"required":[...]}}.
     * We parse it with Jackson, then build the {@code InputSchema} by populating
     * its {@code properties} with individual {@link JsonValue} entries and its
     * {@code required} list, matching the Anthropic SDK's builder contract.
     */
    @SuppressWarnings("unchecked")
    static Tool buildTool(ToolSchema schema) {
        MethodObserver methodObserver = observer.forMethod("buildTool");
        methodObserver.arguments(i -> i
                .valueObject(schema, "schema"))
                .throwWhenInvalid();
        try {
            // Parse the full schema JSON into a Map so we can pull out properties
            // and required fields individually.
            Map<String, Object> schemaMap = MAPPER.readValue(
                    schema.parametersJson(),
                    new TypeReference<>() {
                    });

            Tool.InputSchema.Builder inputSchemaBuilder = Tool.InputSchema.builder();

            // Populate individual property definitions
            Map<String, Object> properties = (Map<String, Object>) schemaMap.get("properties");
            if (properties != null && !properties.isEmpty()) {
                Tool.InputSchema.Properties.Builder propsBuilder = Tool.InputSchema.Properties.builder();
                for (Map.Entry<String, Object> entry : properties.entrySet()) {
                    propsBuilder.putAdditionalProperty(
                            entry.getKey(),
                            JsonValue.from(entry.getValue()));
                }
                inputSchemaBuilder.properties(propsBuilder.build());
            }

            // Populate required field list
            List<String> required = (List<String>) schemaMap.get("required");
            if (required != null && !required.isEmpty()) {
                inputSchemaBuilder.required(required);
            }

            return Tool.builder()
                    .name(schema.name())
                    .description(schema.description())
                    .inputSchema(inputSchemaBuilder.build())
                    .build();

        } catch (Exception e) {
            methodObserver.noticeError("jsonParse", e, Handling.WRAPPED);
            throw new IllegalArgumentException(
                    "Failed to parse ToolSchema.parametersJson for tool '" + schema.name() + "': " + e.getMessage(), e);
        }
    }

    private static String serializeInput(ToolUseBlock toolUseBlock) {
        try {
            return MAPPER.writeValueAsString(toolUseBlock._input());
        } catch (Exception e) {
            observer.noticeError("serializeInput", "jsonSerialize", e, Handling.WRAPPED);
            throw new IllegalStateException(
                    "Failed to serialize tool use input to JSON: " + e.getMessage(), e);
        }
    }
}
