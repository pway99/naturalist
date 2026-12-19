package com.naturalist.textgeneration.anthropic;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.TextBlockParam;
import com.anthropic.models.messages.Tool;
import com.anthropic.models.messages.ToolChoice;
import com.anthropic.models.messages.ToolChoiceTool;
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
import com.naturalist.textgeneration.TextGenerationService;
import com.naturalist.vision.ToolResult;
import com.naturalist.vision.ToolSchema;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Anthropic Java SDK implementation of {@link TextGenerationService}.
 *
 * <p>Mirrors {@code AnthropicVisionService} but without image content blocks —
 * text-only messages with tool use for structured output. Used for parent rank
 * enrichment (Durrell descriptions grounded in authority content).
 *
 * <p>Prompt caching is enabled: the system prompt block is marked with
 * {@code cache_control: ephemeral} so that the fixed prompt prefix is cached
 * across calls.
 *
 * <p>The credential is the {@link #CREDENTIAL} secret, supplied by the kernel
 * {@link SecretProvider} and resolved once at construction. It is never read from the
 * process environment, nor through the SDK's own environment lookup (ADR-028).
 *
 * <p>Only the HTTP call is wrapped, by the {@value #STRATEGY} timeout through the {@link Resilience}
 * facade; building the request and parsing the answer stay on the calling thread.
 */
@Resilient(name = AnthropicTextGenerationService.STRATEGY)
public class AnthropicTextGenerationService implements TextGenerationService {

    /** The resilience strategy bounding the model call; the composition root registers its timeout. */
    public static final String STRATEGY = "textgeneration.enrichment";

    /** The one secret this adapter resolves, at construction (ADR-028). */
    static final SecretName CREDENTIAL = SecretName.of("model-credential");

    private static final Observer observer = Observer.forClass(AnthropicTextGenerationService.class);

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AnthropicTextGenerationConfig config;
    private final AnthropicClient client;
    private final Resilience resilience;

    public AnthropicTextGenerationService(AnthropicTextGenerationConfig config, SecretProvider secrets,
                                          Resilience resilience) {
        this.config = Objects.requireNonNull(config, "config");
        this.resilience = Objects.requireNonNull(resilience, "resilience");
        Secret credential = Objects.requireNonNull(secrets, "secrets").require(CREDENTIAL);
        this.client = AnthropicOkHttpClient.builder().apiKey(credential.value()).build();
    }

    @Override
    public ToolResult generate(ToolSchema tool, String systemPrompt, String userPrompt) {
        MethodObserver methodObserver = observer.forMethod("generate");
        methodObserver.arguments(i -> i
                .valueObject(tool, "tool")
                .notBlank(systemPrompt, "systemPrompt")
                .notBlank(userPrompt, "userPrompt"))
                .throwWhenInvalid();

        // 1. Build the tool definition from the ToolSchema
        Tool toolDef = buildTool(tool);

        // 2. Build the system prompt block with cache_control for prompt caching
        TextBlockParam systemBlock = TextBlockParam.builder()
                .text(systemPrompt)
                .cacheControl(CacheControlEphemeral.builder().build())
                .build();

        // 3. Build the user text block
        ContentBlockParam textBlock = ContentBlockParam.ofText(
                TextBlockParam.builder()
                        .text(userPrompt)
                        .build());

        // 4. Send the request, forcing the model to use the named tool
        MessageCreateParams params = MessageCreateParams.builder()
                .model(config.model())
                .maxTokens(config.maxTokens())
                .systemOfTextBlockParams(List.of(systemBlock))
                .addUserMessageOfContentBlockParams(List.of(textBlock))
                .addTool(toolDef)
                .toolChoice(ToolChoice.ofTool(
                        ToolChoiceTool.builder()
                                .name(tool.name())
                                .build()))
                .build();

        Message message = resilience.timeout(STRATEGY).execute(() -> client.messages().create(params));

        // 5. Extract the tool_use block from the response
        //    A reply with no tool_use block is the vendor misbehaving, not bad input (J3).
        Optional<ToolUseBlock> toolUse = message.content().stream()
                .flatMap(block -> block.toolUse().stream())
                .findFirst();
        methodObserver.state(i -> i.isPresent(toolUse, "replyHasToolUse")).throwWhenInvalid();
        ToolUseBlock toolUseBlock = toolUse.orElseThrow();

        // 6. Serialize the raw input JsonValue to a JSON string
        String argumentsJson = serializeInput(toolUseBlock);

        return new ToolResult(toolUseBlock.name(), argumentsJson);
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    @SuppressWarnings("unchecked")
    private static Tool buildTool(ToolSchema schema) {
        try {
            Map<String, Object> schemaMap = MAPPER.readValue(
                    schema.parametersJson(),
                    new TypeReference<>() {
                    });

            Tool.InputSchema.Builder inputSchemaBuilder = Tool.InputSchema.builder();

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
            observer.noticeError("buildTool", "jsonParse", e, Handling.WRAPPED);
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
