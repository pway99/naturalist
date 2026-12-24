package com.naturalist.vision;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.ResilienceExempt;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * The shared stand-in for the language model's vision, for every test: no test writes its own. It identifies the
 * organism the prompt's target words ask for, from the {@link CataloguedSightingTestEntitySource} of the shared
 * {@link NaturalistDatabase} ({@link TestVisionIdentifiers} names them), each under the EOL page that EOL's mock and the
 * organism catalogues use. The rest of the reply, and the whole of a follow-up turn's, is generated from the tool's
 * schema ({@link WrittenReply}). Afterwards a test reads what the model was asked.
 *
 * <p>A test that needs another reply sets it ({@link #answer}, {@link #answerWhen}, {@link #answerFollowUp}), and that
 * wins over the catalogue; either turn can be unavailable. Words that match nothing are refused rather than answered
 * with an invented identification. It plays two turns, the most an identification takes: a third is refused.
 */
@ResilienceExempt(reason = "in-memory client; performs no I/O")
public final class VisionServiceMock implements VisionService {

    /** What an unavailable model throws on the first turn. */
    public static final String UNAVAILABLE = "model unavailable";

    /** What a model that cannot read the photo throws. */
    public static final String UNREADABLE = "image cannot be read";

    /** What an unavailable model throws on the follow-up turn. */
    public static final String FOLLOW_UP_UNAVAILABLE = "model unavailable on the follow-up turn";

    private static final Observer observer = Observer.forClass(VisionServiceMock.class);

    private final NaturalistDatabase database;
    private final List<Answer> answers = new CopyOnWriteArrayList<>();
    private final List<ReceivedCall> receivedCalls = new CopyOnWriteArrayList<>();
    private final List<String> followUps = new CopyOnWriteArrayList<>();
    private volatile boolean unavailable;
    private volatile boolean unreadable;
    private volatile boolean followUpUnavailable;
    private volatile @Nullable String followUpAnswer;

    public VisionServiceMock(NaturalistDatabase database) {
        observer.arguments("constructor", i -> i
                .notNull(database, "database"))
                .throwWhenInvalid();
        this.database = database;
    }

    /** Answers every photo with {@code argumentsJson}, unless a later answer matches it. */
    public VisionServiceMock answer(String argumentsJson) {
        observer.arguments("answer", i -> i
                .notBlank(argumentsJson, "argumentsJson"))
                .throwWhenInvalid();
        answers.add(new Answer("", argumentsJson));
        return this;
    }

    /** Answers a photo whose system prompt contains {@code text}. The latest answer that matches a photo wins. */
    public VisionServiceMock answerWhen(String text, String argumentsJson) {
        observer.arguments("answerWhen", i -> i
                .notBlank(text, "text")
                .notBlank(argumentsJson, "argumentsJson"))
                .throwWhenInvalid();
        answers.add(new Answer(text, argumentsJson));
        return this;
    }

    /** Answers the follow-up turn with {@code argumentsJson}. */
    public VisionServiceMock answerFollowUp(String argumentsJson) {
        observer.arguments("answerFollowUp", i -> i
                .notBlank(argumentsJson, "argumentsJson"))
                .throwWhenInvalid();
        followUpAnswer = argumentsJson;
        return this;
    }

    /** Fails every first turn from now on, as a provider outage does. */
    public VisionServiceMock unavailable() {
        unavailable = true;
        return this;
    }

    /** Refuses every photo from now on, as an adapter does when the bytes do not decode. */
    public VisionServiceMock unreadable() {
        unreadable = true;
        return this;
    }

    /** Fails every follow-up turn from now on; the first turn still answers. */
    public VisionServiceMock followUpUnavailable() {
        followUpUnavailable = true;
        return this;
    }

    /** Every photo received, oldest first, a failed call's included. */
    public List<ReceivedCall> receivedCalls() {
        return List.copyOf(receivedCalls);
    }

    /** The tool result each follow-up turn sent, oldest first, a failed turn's included. */
    public List<String> followUps() {
        return List.copyOf(followUps);
    }

    @Override
    public VisionExchange identify(Image image, ToolSchema tool, String systemPrompt, String userPrompt) {
        MethodObserver methodObserver = observer.forMethod("identify");
        methodObserver.arguments(i -> i
                .valueObject(image, "image")
                .valueObject(tool, "tool")
                .notBlank(systemPrompt, "systemPrompt")
                .notBlank(userPrompt, "userPrompt"))
                .throwWhenInvalid();
        receivedCalls.add(new ReceivedCall(image, tool, systemPrompt, userPrompt));
        methodObserver.state(i -> i
                .isFalse(unavailable, "unavailable"))
                .throwWhenInvalid(() -> new IllegalStateException(UNAVAILABLE));
        methodObserver.state(i -> i
                .isFalse(unreadable, "unreadable"))
                .throwWhenInvalid(() -> new UnreadableImageException(UNREADABLE));
        Optional<String> answer = answers.reversed().stream()
                .filter(candidate -> systemPrompt.contains(candidate.text()))
                .findFirst()
                .map(Answer::argumentsJson)
                .or(() -> catalogued(tool, systemPrompt));
        methodObserver.state(i -> i
                .isPresent(answer, "answerForPrompt"))
                .throwWhenInvalid();
        return new Exchange(new ToolResult(tool.name(), answer.orElseThrow()), false);
    }

    private Optional<String> catalogued(ToolSchema tool, String systemPrompt) {
        return database.getNamed(CataloguedSightingTestEntitySource.class).entityStream()
                .filter(sighting -> systemPrompt.contains(sighting.target()))
                .findFirst()
                .map(sighting -> WrittenReply.forSchema(tool.parametersJson(), sighting.species())
                        .put("kingdom", sighting.kingdom())
                        .put("class", sighting.className())
                        .put("order", sighting.order())
                        .put("family", sighting.family())
                        .put("genus", sighting.genus())
                        .put("species", sighting.species())
                        .put("identifiedRank", "SPECIES")
                        .put("commonName", sighting.commonName())
                        .toString());
    }

    private record Answer(String text, String argumentsJson) {
    }

    /** One photo the model received. */
    public record ReceivedCall(Image image, ToolSchema tool, String systemPrompt, String userPrompt) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .valueObject(image, "image")
                    .valueObject(tool, "tool")
                    .notBlank(systemPrompt, "systemPrompt")
                    .notBlank(userPrompt, "userPrompt");
        }
    }

    private final class Exchange implements VisionExchange {
        private final ToolResult result;
        private final boolean last;

        private Exchange(ToolResult result, boolean last) {
            this.result = result;
            this.last = last;
        }

        @Override
        public ToolResult result() {
            return result;
        }

        @Override
        public VisionExchange respond(String toolResultJson, ToolSchema nextTool) {
            MethodObserver methodObserver = observer.forMethod("respond");
            methodObserver.arguments(i -> i
                    .notBlank(toolResultJson, "toolResultJson")
                    .valueObject(nextTool, "nextTool"))
                    .throwWhenInvalid();
            methodObserver.state(i -> i
                    .isFalse(last, "thirdTurn"))
                    .throwWhenInvalid();
            followUps.add(toolResultJson);
            methodObserver.state(i -> i
                    .isFalse(followUpUnavailable, "followUpUnavailable"))
                    .throwWhenInvalid(() -> new IllegalStateException(FOLLOW_UP_UNAVAILABLE));
            String answer = followUpAnswer != null ? followUpAnswer
                    : WrittenReply.forSchema(nextTool.parametersJson(), nextTool.name()).toString();
            return new Exchange(new ToolResult(nextTool.name(), answer), true);
        }
    }
}
