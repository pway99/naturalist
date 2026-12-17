package com.naturalist.identification;

import com.naturalist.fieldnotes.Description;
import com.naturalist.textgeneration.TextGenerationService;
import com.naturalist.vision.ToolResult;
import com.naturalist.vision.ToolSchema;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RankDescriptionWriterTest {

    private static final String DESCRIBED = """
            {"descriptionPreschool":"p","descriptionElementary":"e","descriptionSecondary":"s",
             "descriptionUniversity":"u","features":["eight legs","two body parts"]}
            """;

    private static final String DESCRIBED_WITH_EXTRAS = """
            {"descriptionPreschool":"p","descriptionElementary":"e","descriptionSecondary":"s",
             "descriptionUniversity":"u","features":["eight legs"],"huntingStrategy":"AMBUSH"}
            """;

    @Test
    void isPlaceholder_theFallback_isTrue() {
        assertThat(RankDescriptionWriter.isPlaceholder(RankDescriptionWriter.FALLBACK_DESCRIPTION)).isTrue();
    }

    @Test
    void isPlaceholder_theEmDashSpellingStoredByOlderRows_isTrue() {
        String old = "Identified via vision \u2014 description pending.";
        assertThat(RankDescriptionWriter.isPlaceholder(new Description(old, old, old, old))).isTrue();
    }

    @Test
    void isPlaceholder_realText_isFalse() {
        assertThat(RankDescriptionWriter.isPlaceholder(new Description("A wasp.", "A wasp.", "A wasp.", "A wasp.")))
                .isFalse();
    }

    @Test
    void isPlaceholder_null_isFalse() {
        assertThat(RankDescriptionWriter.isPlaceholder(null)).isFalse();
    }

    /** Records each request and answers with a canned tool result, or throws when given none. */
    private static final class CannedTextGeneration implements TextGenerationService {
        private final String argumentsJson;
        private final List<ToolSchema> tools = new ArrayList<ToolSchema>();
        private final List<String> systemPrompts = new ArrayList<String>();

        CannedTextGeneration(String argumentsJson) {
            this.argumentsJson = argumentsJson;
        }

        @Override
        public ToolResult generate(ToolSchema tool, String systemPrompt, String userPrompt) {
            tools.add(tool);
            systemPrompts.add(systemPrompt);
            if (argumentsJson == null) {
                throw new IllegalStateException("model unavailable");
            }
            return new ToolResult(tool.name(), argumentsJson);
        }
    }

    @Test
    void describe_usesExpertWordInPrompt() {
        CannedTextGeneration generation = new CannedTextGeneration(DESCRIBED);

        RankDescription described = new RankDescriptionWriter(generation)
                .describe("Salticidae", "arachnologist", "Jumping spiders have large anterior median eyes.", null);

        assertThat(generation.systemPrompts).singleElement().asString().contains("arachnologist");
        assertThat(described.fallback()).isFalse();
        assertThat(described.description().university()).isEqualTo("u");
        assertThat(described.features()).containsExactly("eight legs", "two body parts");
        assertThat(described.extrasJson()).isNull();
    }

    @Test
    void describe_withExtras_mergesExtrasIntoSchemaAndReturnsThem() {
        CannedTextGeneration generation = new CannedTextGeneration(DESCRIBED_WITH_EXTRAS);
        ReceiverExtrasSchema extras = new ReceiverExtrasSchema("""
                {"huntingStrategy": {"type": "string", "enum": ["WEB", "AMBUSH", "ACTIVE"]}}
                """);

        RankDescription described = new RankDescriptionWriter(generation)
                .describe("Thomisidae", "arachnologist", "Crab spiders wait on flowers.", extras);

        assertThat(generation.tools).singleElement().extracting(ToolSchema::parametersJson).asString()
                .contains("huntingStrategy")
                .contains("descriptionUniversity");
        assertThat(described.fallback()).isFalse();
        assertThat(described.extrasJson()).isEqualTo("{\"huntingStrategy\":\"AMBUSH\"}");
    }

    @Test
    void describe_generationThrows_returnsFallback() {
        CannedTextGeneration generation = new CannedTextGeneration(null);

        RankDescription described = new RankDescriptionWriter(generation)
                .describe("Araneae", "arachnologist", null, null);

        assertThat(described.fallback()).isTrue();
        assertThat(described.description()).isEqualTo(RankDescriptionWriter.FALLBACK_DESCRIPTION);
        assertThat(described.features()).isEmpty();
        assertThat(described.extrasJson()).isNull();
    }

    @Test
    void describe_extrasNameABaseField_returnsFallbackWithoutCallingTheModel() {
        CannedTextGeneration generation = new CannedTextGeneration(DESCRIBED);
        ReceiverExtrasSchema extras = new ReceiverExtrasSchema("{\"features\": {\"type\": \"string\"}}");

        RankDescription described = new RankDescriptionWriter(generation)
                .describe("Araneae", "arachnologist", "Spiders.", extras);

        assertThat(described.fallback()).isTrue();
        assertThat(described.description()).isEqualTo(RankDescriptionWriter.FALLBACK_DESCRIPTION);
        assertThat(generation.tools).isEmpty();
    }

    @Test
    void describe_malformedExtrasSchema_returnsFallbackWithoutCallingTheModel() {
        CannedTextGeneration generation = new CannedTextGeneration(DESCRIBED);

        RankDescription described = new RankDescriptionWriter(generation)
                .describe("Araneae", "arachnologist", "Spiders.", new ReceiverExtrasSchema("{not json"));

        assertThat(described.fallback()).isTrue();
        assertThat(described.description()).isEqualTo(RankDescriptionWriter.FALLBACK_DESCRIPTION);
        assertThat(generation.tools).isEmpty();
    }

    @Test
    void describe_unparseableReply_returnsFallback() {
        CannedTextGeneration generation = new CannedTextGeneration("{\"descriptionPreschool\": \"only one\"}");

        RankDescription described = new RankDescriptionWriter(generation)
                .describe("Araneae", "arachnologist", "Spiders.", null);

        assertThat(described.fallback()).isTrue();
        assertThat(described.description()).isEqualTo(RankDescriptionWriter.FALLBACK_DESCRIPTION);
        assertThat(described.features()).isEmpty();
    }
}
