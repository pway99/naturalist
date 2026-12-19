package com.naturalist.identification;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observable;
import com.naturalist.observability.Observer;
import com.naturalist.vision.ToolResult;
import com.naturalist.vision.ToolSchema;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IdentificationPromptTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static final ReceiverExtras INSECT = new ReceiverExtras("insect",
            """
                    { "beneficial": { "type": "boolean" } }
                    """,
            "Fill this when the subject is an insect.");
    private static final ReceiverExtras ARACHNID = new ReceiverExtras("arachnid",
            """
                    { "huntingStrategy": { "type": "string" } }
                    """,
            "Fill this when the subject is a spider, harvestman, mite or scorpion.");

    private static final String IDENTIFIED_SPIDER = """
            {
              "outcome": "IDENTIFIED",
              "revealsAddress": false,
              "kingdom": "Animalia",
              "class": "Arachnida",
              "order": "Araneae",
              "family": "Thomisidae",
              "genus": "Misumena",
              "species": "Misumena vatia",
              "identifiedRank": "SPECIES",
              "commonName": "goldenrod crab spider",
              "descriptionPreschool": "p",
              "descriptionElementary": "e",
              "descriptionSecondary": "s",
              "descriptionUniversity": "u",
              "features": ["crab-like stance", "", "white body"],
              "confidence": 0.81,
              "evidence": "Laterigrade front legs and a white body on the flower.",
              "alternatives": "[{\\"name\\": \\"Misumenoides formosipes\\", \\"commonName\\": \\"whitebanded crab spider\\", \\"confidence\\": 0.1}]",
              "referenceUrl": "https://eol.org/pages/1185567",
              "routingNote": "Spiders are arachnids, not insects: eight legs, two body parts",
              "arachnid": { "huntingStrategy": "AMBUSH" }
            }
            """;

    /** The names of every violation the Observer finds walking {@code value}, without the observation prefix. */
    private static Set<String> violationsOf(Observable value) {
        MethodObserver methodObserver = Observer.forClass(IdentificationPromptTest.class).forMethod("violationsOf");
        return methodObserver.observable(value, "value").violationNamesRemovingPrefix(methodObserver.observationPoint());
    }

    @Test
    void toolSchema_includesEachReceiversExtrasAsOptionalObject() throws Exception {
        ToolSchema schema = IdentificationPrompt.toolSchema(List.of(INSECT, ARACHNID));

        assertThat(schema.name()).isEqualTo(IdentificationPrompt.TOOL_NAME).isEqualTo("propose_identification");
        JsonNode parameters = MAPPER.readTree(schema.parametersJson());
        List<String> required = new ArrayList<>();
        parameters.get("required").forEach(r -> required.add(r.asText()));
        assertThat(required).containsExactlyInAnyOrder("outcome", "revealsAddress", "kingdom", "identifiedRank",
                "commonName", "descriptionPreschool", "descriptionElementary", "descriptionSecondary",
                "descriptionUniversity", "features", "confidence", "evidence");

        JsonNode properties = parameters.get("properties");
        assertThat(properties.has("addressSeen")).isTrue();
        assertThat(properties.has("class")).isTrue();
        assertThat(properties.has("routingNote")).isTrue();
        assertThat(properties.get("insect").get("type").asText()).isEqualTo("object");
        assertThat(properties.get("insect").get("description").asText()).isEqualTo(INSECT.instruction());
        assertThat(properties.get("insect").get("properties").get("beneficial").get("type").asText())
                .isEqualTo("boolean");
        assertThat(properties.get("arachnid").get("properties").has("huntingStrategy")).isTrue();
    }

    @Test
    void systemPrompt_quotesTargetAndAddressRule() {
        String prompt = IdentificationPrompt.systemPrompt("the spider on the daisy", "Ottawa, Ontario",
                List.of("entomologist", "arachnologist", "botanist"));

        assertThat(prompt)
                .contains("naturalist")
                .contains("\"the spider on the daisy\"")
                .contains("NOT_FOUND")
                .contains("TOO_MANY")
                .contains("revealsAddress")
                .contains("addressSeen")
                .contains("mailbox")
                .contains("licence plate")
                .contains("an entomologist, an arachnologist and a botanist")
                .contains("routingNote")
                .contains("replyNote")
                .contains("Location context: Ottawa, Ontario");
    }

    @Test
    void userPrompt_namesNoGroup_andSaysWhereWhenItIsKnown() {
        assertThat(IdentificationPrompt.userPrompt(null)).isEqualTo("Identify the organism the naturalist asked for.");
        assertThat(IdentificationPrompt.userPrompt("Ottawa, Ontario"))
                .isEqualTo("Identify the organism the naturalist asked for. Location: Ottawa, Ontario");
    }

    @Test
    void parse_identified_buildsLineageWithKingdomAndClass() {
        IdentificationReply reply = IdentificationPrompt.parse(new ToolResult(IdentificationPrompt.TOOL_NAME,
                IDENTIFIED_SPIDER));

        assertThat(reply.outcome()).isEqualTo(IdentificationReply.Outcome.IDENTIFIED);
        assertThat(reply.revealsAddress()).isFalse();
        ProposedAnswer answer = reply.answer();
        assertThat(answer).isNotNull();
        assertThat(answer.lineage()).isEqualTo(new EolProposedLineage("Animalia", "Arachnida", "Araneae",
                "Thomisidae", "Misumena", "Misumena vatia"));
        assertThat(answer.identifiedRank()).isEqualTo("SPECIES");
        assertThat(answer.features()).containsExactly("crab-like stance", "white body");
        assertThat(answer.confidence()).isEqualTo(0.81);
        assertThat(answer.alternatives()).hasSize(1);
        assertThat(answer.alternatives().getFirst().scientificName()).isEqualTo("Misumenoides formosipes");
        assertThat(answer.referenceUrl()).isNotNull();
        assertThat(NamedValues.value(answer.referenceUrl())).isEqualTo("https://eol.org/pages/1185567");
        assertThat(answer.routingNote()).startsWith("Spiders are arachnids");
        assertThat(violationsOf(reply)).isEmpty();
    }

    @Test
    void parse_notFound_hasNoAnswer() {
        IdentificationReply reply = IdentificationPrompt.parse(new ToolResult(IdentificationPrompt.TOOL_NAME,
                """
                        { "outcome": "NOT_FOUND", "revealsAddress": false, "kingdom": "Plantae",
                          "identifiedRank": "ORDER", "commonName": "", "evidence": "Only leaves are visible." }
                        """));

        assertThat(reply.outcome()).isEqualTo(IdentificationReply.Outcome.NOT_FOUND);
        assertThat(reply.answer()).isNull();
        assertThat(reply.revealsAddress()).isFalse();
        assertThat(violationsOf(reply)).isEmpty();
    }

    @Test
    void parse_notFound_carriesTheModelsNote() {
        IdentificationReply reply = IdentificationPrompt.parse(new ToolResult(IdentificationPrompt.TOOL_NAME,
                """
                        { "outcome": "NOT_FOUND", "revealsAddress": false,
                          "replyNote": "  I see a daisy and a leaf, but no spider.  " }
                        """));

        assertThat(reply.modelNote()).isEqualTo("I see a daisy and a leaf, but no spider.");
        assertThat(violationsOf(reply)).isEmpty();
    }

    @Test
    void parse_tooMany_carriesTheModelsNote() {
        IdentificationReply reply = IdentificationPrompt.parse(new ToolResult(IdentificationPrompt.TOOL_NAME,
                """
                        { "outcome": "TOO_MANY", "revealsAddress": false,
                          "replyNote": "There are three bees on the flower." }
                        """));

        assertThat(reply.modelNote()).isEqualTo("There are three bees on the flower.");
    }

    @Test
    void parse_identified_keepsNoNote() {
        IdentificationReply reply = IdentificationPrompt.parse(new ToolResult(IdentificationPrompt.TOOL_NAME,
                IDENTIFIED_SPIDER.replace("\"revealsAddress\": false",
                        "\"revealsAddress\": false, \"replyNote\": \"stray words\"")));

        assertThat(reply.modelNote()).isNull();
    }

    @Test
    void parse_overLongNote_isCutAndCounted() {
        String longNote = "a".repeat(IdentificationOutcome.NotKept.MAX_MODEL_NOTE_LENGTH + 50);
        IdentificationReply reply = IdentificationPrompt.parse(new ToolResult(IdentificationPrompt.TOOL_NAME,
                "{ \"outcome\": \"NOT_FOUND\", \"revealsAddress\": false, \"replyNote\": \"" + longNote + "\" }"));

        assertThat(reply.modelNote()).hasSize(IdentificationOutcome.NotKept.MAX_MODEL_NOTE_LENGTH);
        assertThat(violationsOf(reply)).isEmpty();
        assertThat(counts.violations("IdentificationPrompt.parse.replyNoteLength")).hasSize(1);
    }

    @Test
    void parse_revealsAddress_carriesAddressSeen() {
        IdentificationReply reply = IdentificationPrompt.parse(new ToolResult(IdentificationPrompt.TOOL_NAME,
                IDENTIFIED_SPIDER.replace("\"revealsAddress\": false",
                        "\"revealsAddress\": true, \"addressSeen\": \"house number on the porch post\"")));

        assertThat(reply.revealsAddress()).isTrue();
        assertThat(reply.addressSeen()).isEqualTo("house number on the porch post");
    }

    @Test
    void parse_missingRevealsAddress_treatedAsRevealing() {
        IdentificationReply missing = IdentificationPrompt.parse(new ToolResult(IdentificationPrompt.TOOL_NAME,
                IDENTIFIED_SPIDER.replace("\"revealsAddress\": false,", "")));
        IdentificationReply notBoolean = IdentificationPrompt.parse(new ToolResult(IdentificationPrompt.TOOL_NAME,
                IDENTIFIED_SPIDER.replace("\"revealsAddress\": false", "\"revealsAddress\": \"no\"")));

        assertThat(missing.revealsAddress()).isTrue();
        assertThat(missing.addressSeen()).isNotBlank();
        assertThat(notBoolean.revealsAddress()).isTrue();
        assertThat(notBoolean.addressSeen()).isNotBlank();
        assertThat(violationsOf(missing)).isEmpty();
    }

    @Test
    void parse_extrasBlock_keptAsRawJsonByKey() {
        IdentificationReply reply = IdentificationPrompt.parse(new ToolResult(IdentificationPrompt.TOOL_NAME,
                IDENTIFIED_SPIDER));

        assertThat(reply.answer()).isNotNull();
        assertThat(reply.answer().extrasJson()).containsOnlyKeys("arachnid");
        assertThat(reply.answer().extrasJson().get("arachnid")).isEqualTo("{\"huntingStrategy\":\"AMBUSH\"}");
    }

    @Test
    void parse_commonFieldAsObject_notTakenForExtras() {
        IdentificationReply reply = IdentificationPrompt.parse(new ToolResult(IdentificationPrompt.TOOL_NAME,
                IDENTIFIED_SPIDER.replaceFirst("\"alternatives\": \"[^\n]*\",",
                        "\"alternatives\": { \"name\": \"Misumenoides formosipes\" },")));

        assertThat(reply.answer()).isNotNull();
        assertThat(reply.answer().extrasJson()).containsOnlyKeys("arachnid");
        assertThat(reply.answer().alternatives()).isEmpty();
    }

    @Test
    void parse_notJson_throws() {
        assertThatThrownBy(() -> IdentificationPrompt.parse(new ToolResult(IdentificationPrompt.TOOL_NAME,
                "not json {")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void parse_unknownOutcome_handedOnInvalid() {
        IdentificationReply reply = IdentificationPrompt.parse(new ToolResult(IdentificationPrompt.TOOL_NAME,
                IDENTIFIED_SPIDER.replace("\"outcome\": \"IDENTIFIED\"", "\"outcome\": \"MAYBE\"")));

        // the consumer refuses it when it observes the reply; the parse only hands it on
        assertThat(reply.outcome()).isNull();
        assertThat(violationsOf(reply)).anySatisfy(name -> assertThat(name).endsWith("outcome"));
    }

    @Test
    void toolSchema_duplicateExtrasKey_refused() {
        ReceiverExtras clashesWithCommonField = new ReceiverExtras("routingNote", "{}", "Never.");

        assertThatThrownBy(() -> IdentificationPrompt.toolSchema(List.of(INSECT, INSECT)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("extrasKeyUnique");
        assertThatThrownBy(() -> IdentificationPrompt.toolSchema(List.of(clashesWithCommonField)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("extrasKeyUnique");
    }

    @Test
    void toolSchema_nonObjectExtrasSchema_refused() {
        ReceiverExtras arraySchema = new ReceiverExtras("fungus", "[1, 2]", "Fill this for a fungus.");

        assertThatThrownBy(() -> IdentificationPrompt.toolSchema(List.of(arraySchema)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("extrasSchemaIsObject");
    }

    @Test
    void systemPrompt_blankTarget_refused() {
        assertThatThrownBy(() -> IdentificationPrompt.systemPrompt("  ", null, List.of("entomologist")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("target");
    }

    /** The spider reply with {@code alternatives} replaced by the given JSON string value. */
    private static ProposedAnswer withAlternatives(String alternativesJson) {
        String reply = IDENTIFIED_SPIDER.replaceFirst("\"alternatives\": \"[^\n]*\",",
                Matcher.quoteReplacement("\"alternatives\": " + MAPPER.valueToTree(alternativesJson) + ","));
        return IdentificationPrompt.parse(new ToolResult(IdentificationPrompt.TOOL_NAME, reply)).answer();
    }

    @Test
    void parse_keepsARunnerUpWithNoConfidence() {
        ProposedAnswer answer = withAlternatives("[{\"name\": \"Oncopeltus fasciatus\"}]");

        assertThat(answer.alternatives()).singleElement().satisfies(runnerUp -> {
            assertThat(runnerUp.scientificName()).isEqualTo("Oncopeltus fasciatus");
            assertThat(runnerUp.confidence()).isNull();
        });
        assertThat(counts.violations("IdentificationPrompt.parseAlternatives.confidenceNumeric")).isEmpty();
    }

    @Test
    void parse_countsANonNumericRunnerUpConfidenceAndKeepsTheRunnerUp() {
        ProposedAnswer answer = withAlternatives("[{\"name\": \"Oncopeltus fasciatus\", \"confidence\": \"high\"}]");

        assertThat(counts.violations("IdentificationPrompt.parseAlternatives.confidenceNumeric")).hasSize(1);
        assertThat(answer.alternatives()).singleElement().satisfies(runnerUp -> {
            assertThat(runnerUp.scientificName()).isEqualTo("Oncopeltus fasciatus");
            assertThat(runnerUp.confidence()).isNull();
        });
    }
}
