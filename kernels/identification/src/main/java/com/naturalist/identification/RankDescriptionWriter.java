package com.naturalist.identification;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.textgeneration.TextGenerationService;
import com.naturalist.vision.ToolResult;
import com.naturalist.vision.ToolSchema;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Writes a rank's four Durrell descriptions and its diagnostic features with one text-generation call,
 * worded for the receiving domain's expert ("entomologist", "arachnologist") and, when the domain asks,
 * filling its extra fields too. Shared by the receivers, which call it while preparing a new rank,
 * outside any transaction.
 *
 * <p>Never throws for a failed generation: a call or parse that fails is noticed as swallowed and
 * answers the placeholder description, marked {@link RankDescription#fallback()}.
 */
public final class RankDescriptionWriter {

    /** The placeholder description a rank keeps when its description could not be written. */
    public static final Description FALLBACK_DESCRIPTION = new Description(
            "Identified via vision -- description pending.",
            "Identified via vision -- description pending.",
            "Identified via vision -- description pending.",
            "Identified via vision -- description pending.");

    /** The spelling of the placeholder that rows written by older code hold. */
    private static final String EM_DASH_PLACEHOLDER = "Identified via vision \u2014 description pending.";

    /**
     * Whether {@code description} is still a placeholder: all four levels read as the fallback's text, in
     * either its {@code --} or its older em-dash spelling. A null description is not one.
     */
    public static boolean isPlaceholder(@Nullable Description description) {
        if (observer.arguments("isPlaceholder", i -> i.valueObject(description, "description"))
                .observe(Level.WARN).isNotValid()) {
            return false;
        }
        return isPlaceholderText(description, FALLBACK_DESCRIPTION.preschool())
                || isPlaceholderText(description, EM_DASH_PLACEHOLDER);
    }

    private static boolean isPlaceholderText(Description description, String text) {
        return text.equals(description.preschool()) && text.equals(description.elementary())
                && text.equals(description.secondary()) && text.equals(description.university());
    }

    private static final String TOOL_NAME = "describe_taxon";

    private static final String SCHEMA = """
            {
              "type": "object",
              "required": ["descriptionPreschool", "descriptionElementary",
                           "descriptionSecondary", "descriptionUniversity", "features"],
              "properties": {
                "descriptionPreschool":    { "type": "string", "description": "Durrell preschool-level description" },
                "descriptionElementary":   { "type": "string", "description": "Durrell elementary-level description" },
                "descriptionSecondary":    { "type": "string", "description": "Durrell secondary-level description" },
                "descriptionUniversity":   { "type": "string", "description": "Durrell university-level description" },
                "features":                { "type": "array", "items": { "type": "string" }, "description": "Diagnostic morphological features for this rank, ordered conspicuous to diagnostic" }
              }
            }
            """;

    /** The base schema's property names, which an extras block may not reuse. */
    private static final Set<String> BASE_FIELDS = Set.of("descriptionPreschool", "descriptionElementary",
            "descriptionSecondary", "descriptionUniversity", "features");

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final Observer observer = Observer.forClass(RankDescriptionWriter.class);

    private final TextGenerationService textGeneration;

    public RankDescriptionWriter(TextGenerationService textGeneration) {
        observer.arguments("constructor", i -> i
                .notNull(textGeneration, "textGeneration"))
                .throwWhenInvalid();
        this.textGeneration = textGeneration;
    }

    /**
     * Describes {@code taxonName} as a {@code expertWord} would, grounded in {@code sourceText} when given
     * (an authority's page for the taxon), and fills {@code extras}' fields when given.
     */
    public RankDescription describe(String taxonName, String expertWord, @Nullable String sourceText,
                                    @Nullable ReceiverExtrasSchema extras) {
        MethodObserver methodObserver = observer.forMethod("describe");
        methodObserver.arguments(i -> i
                .notBlank(taxonName, "taxonName")
                .notBlank(expertWord, "expertWord")
                .valueObjectOrNull(extras, "extras"))
                .throwWhenInvalid();

        ObjectNode extrasProperties;
        ToolSchema tool;
        try {
            extrasProperties = extras == null ? null : (ObjectNode) MAPPER.readTree(extras.schemaJson());
            tool = new ToolSchema(TOOL_NAME,
                    "Generate Durrell descriptions and diagnostic features for a taxon.",
                    schemaWith(extrasProperties));
        } catch (Exception e) {
            // a receiver's malformed extras block: the rank keeps the placeholder rather than failing the hand-off
            methodObserver.noticeError("extrasSchemaParse", e, Handling.SWALLOWED);
            return fallback();
        }
        // a receiver's extras field named like a base field would overwrite it: a wiring defect, so the
        // rank keeps the placeholder, as for an unparseable extras block
        if (methodObserver.state(s -> s
                .isFalse(namesABaseField(extrasProperties), "extrasNameABaseField"))
                .observe(Level.WARN)
                .isNotValid()) {
            return fallback();
        }

        ToolResult result;
        try {
            result = textGeneration.generate(tool, systemPrompt(expertWord, sourceText != null, extras != null),
                    userPrompt(taxonName, sourceText));
        } catch (Exception e) {
            methodObserver.noticeError("generate", e, Handling.SWALLOWED);
            return fallback();
        }

        try {
            JsonNode node = MAPPER.readTree(result.argumentsJson());
            Description description = new Description(
                    node.get("descriptionPreschool").asText(),
                    node.get("descriptionElementary").asText(),
                    node.get("descriptionSecondary").asText(),
                    node.get("descriptionUniversity").asText());
            ArrayList<String> features = new ArrayList<String>();
            if (node.hasNonNull("features") && node.get("features").isArray()) {
                for (JsonNode f : node.get("features")) {
                    if (f.isTextual() && !f.asText().isBlank()) {
                        features.add(f.asText());
                    }
                }
            }
            return new RankDescription(description, List.copyOf(features), extrasOf(node, extrasProperties), Boolean.FALSE);
        } catch (Exception e) {
            methodObserver.noticeError("jsonParse", e, Handling.SWALLOWED);
            return fallback();
        }
    }

    private static RankDescription fallback() {
        return new RankDescription(FALLBACK_DESCRIPTION, List.of(), null, Boolean.TRUE);
    }

    /** True when an extras property has the name of one of the base schema's properties. */
    private static boolean namesABaseField(@Nullable ObjectNode extrasProperties) {
        if (extrasProperties == null) {
            return false;
        }
        for (Map.Entry<String, JsonNode> property : extrasProperties.properties()) {
            if (BASE_FIELDS.contains(property.getKey())) {
                return true;
            }
        }
        return false;
    }

    /** The base schema, with the extras' properties merged into its {@code properties} when given. */
    private static String schemaWith(@Nullable ObjectNode extrasProperties) throws Exception {
        if (extrasProperties == null) {
            return SCHEMA;
        }
        ObjectNode schema = (ObjectNode) MAPPER.readTree(SCHEMA);
        ObjectNode properties = (ObjectNode) schema.get("properties");
        for (Map.Entry<String, JsonNode> field : extrasProperties.properties()) {
            properties.set(field.getKey(), field.getValue());
        }
        return MAPPER.writeValueAsString(schema);
    }

    /** The extras' fields the model filled, as one JSON object; null when none were asked for or filled. */
    private static @Nullable String extrasOf(JsonNode node, @Nullable ObjectNode extrasProperties) throws Exception {
        if (extrasProperties == null) {
            return null;
        }
        ObjectNode filled = MAPPER.createObjectNode();
        for (Map.Entry<String, JsonNode> property : extrasProperties.properties()) {
            if (node.hasNonNull(property.getKey())) {
                filled.set(property.getKey(), node.get(property.getKey()));
            }
        }
        return filled.isEmpty() ? null : MAPPER.writeValueAsString(filled);
    }

    private static String systemPrompt(String expertWord, boolean hasSource, boolean hasExtras) {
        String grounding = hasSource
                ? """
                Given authoritative reference content about a taxon, produce four Durrell-level
                descriptions grounded in the provided content. Do not invent facts -- only reshape
                what the source says.
                """
                : """
                No reference content is available for this taxon. Produce four Durrell-level
                descriptions from well-established knowledge only, and keep them general where
                you are unsure.
                """;
        String extras = hasExtras
                ? "Also fill the remaining fields of the tool when the taxon as a whole supports a value.\n"
                : "";
        return "You are an expert " + expertWord + ".\n"
                + grounding
                + """
                Also extract the diagnostic morphological features that characterise this
                taxon, ordered from most conspicuous to most diagnostic.
                """
                + extras;
    }

    private static String userPrompt(String taxonName, @Nullable String sourceText) {
        return sourceText == null
                ? "Taxon: " + taxonName
                : "Taxon: " + taxonName + "\n\nAuthority content:\n" + sourceText;
    }
}
