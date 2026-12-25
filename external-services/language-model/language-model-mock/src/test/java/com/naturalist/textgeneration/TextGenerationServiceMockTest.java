package com.naturalist.textgeneration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.vision.ToolResult;
import com.naturalist.vision.ToolSchema;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TextGenerationServiceMockTest {

    private static final ToolSchema TOOL = new ToolSchema("describe_taxon", "Describe", "{}");

    private final TextGenerationServiceMock model = new TextGenerationServiceMock();

    @Test
    void generate_answersAsTheAskedTool_andKeepsTheRequest() {
        model.answer("{\"a\": 1}");

        assertThat(model.generate(TOOL, "system", "user")).isEqualTo(new ToolResult("describe_taxon", "{\"a\": 1}"));
        assertThat(model.receivedCalls())
                .containsExactly(new TextGenerationServiceMock.ReceivedCall(TOOL, "system", "user"));
        assertThat(model.userPrompts()).containsExactly("user");
    }

    @Test
    void generate_theLatestMatchingAnswerWins() {
        model.answer("{\"any\": 1}").answerWhen("Apidae", "{\"bee\": 1}");

        assertThat(model.generate(TOOL, "system", "Taxon: Apidae").argumentsJson()).isEqualTo("{\"bee\": 1}");
        assertThat(model.generate(TOOL, "system", "Taxon: Vespidae").argumentsJson()).isEqualTo("{\"any\": 1}");
    }

    /** One field of each kind a tool's schema asks for. */
    private static final ToolSchema EVERY_KIND = new ToolSchema("describe_taxon", "Describe", """
            {"type": "object", "properties": {
              "description": {"type": "string"},
              "habit": {"type": "string", "enum": ["TREE", "SHRUB"]},
              "note": {"type": ["null", "string"]},
              "features": {"type": "array", "items": {"type": "string"}},
              "guilds": {"type": "array", "items": {"type": "string", "enum": ["POLLINATOR", "PREDATOR"]}},
              "beneficial": {"type": "boolean"},
              "confidence": {"type": "number", "minimum": 0.5},
              "count": {"type": "integer"},
              "size": {"type": "object", "properties": {"unit": {"type": "string", "enum": ["MM"]}}}
            }}
            """);

    @Test
    void generate_writesEveryFieldTheSchemaAsksFor_namingThePromptsSubject() throws Exception {
        String reply = model.generate(EVERY_KIND, "system", "Taxon: Quercus agrifolia\n\nAuthority content:\nOaks")
                .argumentsJson();

        assertThat(new ObjectMapper().readTree(reply)).isEqualTo(new ObjectMapper().readTree("""
                {"description": "Quercus agrifolia: description", "habit": "TREE", "note": null,
                 "features": ["Quercus agrifolia: features"], "guilds": ["POLLINATOR"], "beneficial": false,
                 "confidence": 0.5, "count": 0, "size": {"unit": "MM"}}
                """));
        assertThat(reply).contains(TextGenerationServiceMock.written("Quercus agrifolia", "description"));
    }

    @Test
    void generate_aFieldIsFilledOrLeftOut_onlyWhereTheSchemaAsksForIt() {
        model.fill("habit", "SHRUB").leaveOut("note").fill("notInTheSchema", "x");

        assertThat(model.generate(EVERY_KIND, "system", "Taxon: Quercus").argumentsJson())
                .contains("\"habit\":\"SHRUB\"").doesNotContain("note", "notInTheSchema");
    }

    @Test
    void generate_aSchemaFieldOfAnUnknownType_isRefused() {
        ToolSchema untyped = new ToolSchema("t", "d", "{\"properties\": {\"a\": {}}}");

        assertThatThrownBy(() -> model.generate(untyped, "system", "user"))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("knownFieldType");
    }

    @Test
    void generate_unavailable_failsAndStillKeepsTheRequest() {
        model.answer("{}").unavailable();

        assertThatThrownBy(() -> model.generate(TOOL, "system", "user"))
                .hasMessage(TextGenerationServiceMock.UNAVAILABLE);
        assertThat(model.userPrompts()).containsExactly("user");
    }

    @Test
    void generate_aBlankPrompt_isRefusedAsTheRealClientRefusesIt() {
        model.answer("{}");

        assertThatThrownBy(() -> model.generate(TOOL, "system", " ")).isInstanceOf(InvariantViolationException.class);
        assertThat(model.receivedCalls()).isEmpty();
    }
}
