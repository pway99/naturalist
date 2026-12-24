package com.naturalist.identification;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.fieldnotes.Description;
import com.naturalist.test.context.Wired;
import com.naturalist.textgeneration.TextGenerationServiceMock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;


import static org.assertj.core.api.Assertions.assertThat;

class RankDescriptionWriterImplTest {

    private static final String DESCRIBED = """
            {"descriptionPreschool":"p","descriptionElementary":"e","descriptionSecondary":"s",
             "descriptionUniversity":"u","features":["eight legs","two body parts"]}
            """;

    private static final String DESCRIBED_WITH_EXTRAS = """
            {"descriptionPreschool":"p","descriptionElementary":"e","descriptionSecondary":"s",
             "descriptionUniversity":"u","features":["eight legs"],"huntingStrategy":"AMBUSH"}
            """;

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    RankDescriptionWriter writer;

    /** The graph's language model: set before a call, read after it. */
    private TextGenerationServiceMock model() {
        return nte.get(TextGenerationServiceMock.class);
    }

    @Test
    void describe_usesExpertWordInPrompt() {
        model().answer(DESCRIBED);

        RankDescription described = writer.describe("Salticidae", "arachnologist", "Jumping spiders have large anterior median eyes.", null);

        assertThat(model().receivedCalls()).singleElement()
                .extracting(TextGenerationServiceMock.ReceivedCall::systemPrompt).asString().contains("arachnologist");
        assertThat(described.fallback()).isFalse();
        assertThat(described.description().university()).isEqualTo("u");
        assertThat(described.features()).containsExactly("eight legs", "two body parts");
        assertThat(described.extrasJson()).isNull();
    }

    @Test
    void describe_withExtras_mergesExtrasIntoSchemaAndReturnsThem() {
        model().answer(DESCRIBED_WITH_EXTRAS);
        ReceiverExtrasSchema extras = new ReceiverExtrasSchema("""
                {"huntingStrategy": {"type": "string", "enum": ["WEB", "AMBUSH", "ACTIVE"]}}
                """);

        RankDescription described = writer.describe("Thomisidae", "arachnologist", "Crab spiders wait on flowers.", extras);

        assertThat(model().receivedCalls()).singleElement()
                .extracting(request -> request.tool().parametersJson()).asString()
                .contains("huntingStrategy")
                .contains("descriptionUniversity");
        assertThat(described.fallback()).isFalse();
        assertThat(described.extrasJson()).isEqualTo("{\"huntingStrategy\":\"AMBUSH\"}");
    }

    @Test
    void describe_generationThrows_returnsFallback() {
        model().unavailable();

        RankDescription described = writer.describe("Araneae", "arachnologist", null, null);

        assertThat(described.fallback()).isTrue();
        assertThat(described.description()).isEqualTo(Description.PLACEHOLDER);
        assertThat(described.features()).isEmpty();
        assertThat(described.extrasJson()).isNull();
    }

    @Test
    void describe_extrasNameABaseField_returnsFallbackWithoutCallingTheModel() {
        model().answer(DESCRIBED);
        ReceiverExtrasSchema extras = new ReceiverExtrasSchema("{\"features\": {\"type\": \"string\"}}");

        RankDescription described = writer.describe("Araneae", "arachnologist", "Spiders.", extras);

        assertThat(described.fallback()).isTrue();
        assertThat(described.description()).isEqualTo(Description.PLACEHOLDER);
        assertThat(model().receivedCalls()).isEmpty();
    }

    @Test
    void describe_malformedExtrasSchema_returnsFallbackWithoutCallingTheModel() {
        model().answer(DESCRIBED);

        RankDescription described = writer.describe("Araneae", "arachnologist", "Spiders.", new ReceiverExtrasSchema("{not json"));

        assertThat(described.fallback()).isTrue();
        assertThat(described.description()).isEqualTo(Description.PLACEHOLDER);
        assertThat(model().receivedCalls()).isEmpty();
    }

    @Test
    void describe_unparseableReply_returnsFallback() {
        model().answer("{\"descriptionPreschool\": \"only one\"}");

        RankDescription described = writer.describe("Araneae", "arachnologist", "Spiders.", null);

        assertThat(described.fallback()).isTrue();
        assertThat(described.description()).isEqualTo(Description.PLACEHOLDER);
        assertThat(described.features()).isEmpty();
    }
}
