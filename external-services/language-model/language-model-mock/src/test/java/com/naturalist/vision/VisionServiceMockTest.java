package com.naturalist.vision;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VisionServiceMockTest {

    private static final Image PHOTO = new Image(new byte[]{1}, "image/jpeg");
    private static final ToolSchema PROPOSE = new ToolSchema("propose", "Propose", "{}");
    private static final ToolSchema RESOLVE = new ToolSchema("resolve", "Resolve", "{}");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    private final VisionServiceMock model = new VisionServiceMock(nte);

    @Test
    void identify_answersByPrompt_andKeepsTheRequest() {
        model.answer("{\"any\": 1}").answerWhen("the bee", "{\"bee\": 1}");

        assertThat(model.identify(PHOTO, PROPOSE, "find the bee", "Read this photo.").result())
                .isEqualTo(new ToolResult("propose", "{\"bee\": 1}"));
        assertThat(model.identify(PHOTO, PROPOSE, "find the spider", "Read this photo.").result().argumentsJson())
                .isEqualTo("{\"any\": 1}");
        assertThat(model.receivedCalls()).extracting(VisionServiceMock.ReceivedCall::systemPrompt)
                .containsExactly("find the bee", "find the spider");
    }

    @Test
    void respond_answersTheFollowUp_andRefusesAThirdTurn() {
        VisionExchange first = model.answer("{}").answerFollowUp("{\"reuse\": 1}").identify(PHOTO, PROPOSE, "system", "Read this photo.");

        VisionExchange second = first.respond("{\"candidates\": []}", RESOLVE);

        assertThat(second.result()).isEqualTo(new ToolResult("resolve", "{\"reuse\": 1}"));
        assertThat(model.followUps()).containsExactly("{\"candidates\": []}");
        assertThatThrownBy(() -> second.respond("{}", RESOLVE))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("thirdTurn");
    }

    @Test
    void identify_answersTheOrganismTheTargetWordsAskFor() {
        ToolSchema describe = new ToolSchema("describe", "Describe", """
                {"properties": {"evidence": {"type": "string"}, "replyNote": {"type": ["string", "null"]}}}
                """);

        String reply = model.identify(PHOTO, describe, "identify: \"" + TestVisionIdentifiers.HoneyBee.target + "\"", "Read this photo.")
                .result().argumentsJson();

        assertThat(reply).contains("\"species\":\"Apis mellifera\"")
                .contains("\"evidence\":\"Apis mellifera: evidence\"").contains("\"replyNote\":null");
    }

    @Test
    void identify_aSetAnswerWinsOverTheCatalogue() {
        model.answer("{\"any\": 1}");

        assertThat(model.identify(PHOTO, PROPOSE, TestVisionIdentifiers.HoneyBee.target, "Read this photo.").result().argumentsJson())
                .isEqualTo("{\"any\": 1}");
    }

    @Test
    void identify_wordsThatMatchNothing_areRefused() {
        assertThatThrownBy(() -> model.identify(PHOTO, PROPOSE, TestVisionIdentifiers.NotFound.target, "Read this photo."))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("answerForPrompt");
    }

    @Test
    void respond_withNoAnswerSet_generatesOneFromTheNextToolsSchema() {
        ToolSchema decide = new ToolSchema("decide", "Decide", """
                {"properties": {"decision": {"type": "string", "enum": ["reuse", "new"]}}}
                """);

        VisionExchange second = model.answer("{}").identify(PHOTO, PROPOSE, "system", "Read this photo.").respond("{}", decide);

        assertThat(second.result()).isEqualTo(new ToolResult("decide", "{\"decision\":\"reuse\"}"));
    }

    @Test
    void eachTurnCanBeUnavailable() {
        VisionExchange first = model.answer("{}").followUpUnavailable().identify(PHOTO, PROPOSE, "system", "Read this photo.");

        assertThatThrownBy(() -> first.respond("{}", RESOLVE)).hasMessage(VisionServiceMock.FOLLOW_UP_UNAVAILABLE);
        model.unavailable();
        assertThatThrownBy(() -> model.identify(PHOTO, PROPOSE, "system", "Read this photo.")).hasMessage(VisionServiceMock.UNAVAILABLE);
        assertThat(model.receivedCalls()).hasSize(2);
    }

    @Test
    void unreadable_refusesThePhotoAsTheAdapterDoes() {
        VisionServiceMock model = new VisionServiceMock(nte).unreadable();

        assertThatThrownBy(() -> model.identify(PHOTO, PROPOSE, "system", "Read this photo."))
                .isExactlyInstanceOf(UnreadableImageException.class)
                .hasMessage(VisionServiceMock.UNREADABLE);
    }
}
