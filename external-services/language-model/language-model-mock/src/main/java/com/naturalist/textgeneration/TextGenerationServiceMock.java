package com.naturalist.textgeneration;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.ResilienceExempt;
import com.naturalist.vision.ToolResult;
import com.naturalist.vision.ToolSchema;
import com.naturalist.vision.WrittenReply;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * The shared stand-in for the language model's text generation, for every test: no test writes its own. It writes its
 * reply from the request: every field the tool's schema asks for, its text naming the prompt's subject
 * ({@link #written}), so an ordinary test sets nothing up. Afterwards a test reads what the model was asked.
 *
 * <p>A test that needs one value sets that field ({@link #fill}, {@link #leaveOut}); one that needs a whole reply, such
 * as a malformed one, sets it ({@link #answer}, {@link #answerWhen}); {@link #unavailable} plays an outage. A test that
 * expects no call says so: {@code receivedCalls()} is empty.
 */
@ResilienceExempt(reason = "in-memory client; performs no I/O")
public final class TextGenerationServiceMock implements TextGenerationService {

    /** What an unavailable model throws. */
    public static final String UNAVAILABLE = "model unavailable";

    private static final Observer observer = Observer.forClass(TextGenerationServiceMock.class);

    private final List<Answer> answers = new CopyOnWriteArrayList<>();
    private final Map<String, String> filled = new ConcurrentHashMap<>();
    private final Set<String> leftOut = ConcurrentHashMap.newKeySet();
    private final List<ReceivedCall> receivedCalls = new CopyOnWriteArrayList<>();
    private volatile boolean unavailable;

    /** The text the model writes for {@code field} when asked about {@code subject}, such as a taxon's name. */
    public static String written(String subject, String field) {
        observer.arguments("written", i -> i
                .notBlank(subject, "subject")
                .notBlank(field, "field"))
                .throwWhenInvalid();
        return WrittenReply.text(subject, field);
    }

    /** Writes {@code value} in {@code field} of every reply whose schema asks for that field. */
    public TextGenerationServiceMock fill(String field, String value) {
        observer.arguments("fill", i -> i
                .notBlank(field, "field")
                .notBlank(value, "value"))
                .throwWhenInvalid();
        filled.put(field, value);
        leftOut.remove(field);
        return this;
    }

    /** Leaves {@code field} out of every reply, as the model does when it cannot tell. */
    public TextGenerationServiceMock leaveOut(String field) {
        observer.arguments("leaveOut", i -> i
                .notBlank(field, "field"))
                .throwWhenInvalid();
        leftOut.add(field);
        filled.remove(field);
        return this;
    }

    /** Answers every call with exactly {@code argumentsJson}, unless a later answer matches it. */
    public TextGenerationServiceMock answer(String argumentsJson) {
        observer.arguments("answer", i -> i
                .notBlank(argumentsJson, "argumentsJson"))
                .throwWhenInvalid();
        answers.add(new Answer("", argumentsJson));
        return this;
    }

    /** Answers a call whose user prompt contains {@code text} with exactly {@code argumentsJson}. The latest answer that matches a call wins. */
    public TextGenerationServiceMock answerWhen(String text, String argumentsJson) {
        observer.arguments("answerWhen", i -> i
                .notBlank(text, "text")
                .notBlank(argumentsJson, "argumentsJson"))
                .throwWhenInvalid();
        answers.add(new Answer(text, argumentsJson));
        return this;
    }

    /** Fails every call from now on, as a provider outage does. */
    public TextGenerationServiceMock unavailable() {
        unavailable = true;
        return this;
    }

    /** Every call received, oldest first, a failed one included. */
    public List<ReceivedCall> receivedCalls() {
        return List.copyOf(receivedCalls);
    }

    /** The user prompt of every call received, oldest first. */
    public List<String> userPrompts() {
        return receivedCalls.stream().map(ReceivedCall::userPrompt).toList();
    }

    @Override
    public ToolResult generate(ToolSchema tool, String systemPrompt, String userPrompt) {
        MethodObserver methodObserver = observer.forMethod("generate");
        methodObserver.arguments(i -> i
                .valueObject(tool, "tool")
                .notBlank(systemPrompt, "systemPrompt")
                .notBlank(userPrompt, "userPrompt"))
                .throwWhenInvalid();
        receivedCalls.add(new ReceivedCall(tool, systemPrompt, userPrompt));
        methodObserver.state(i -> i
                .isFalse(unavailable, "unavailable"))
                .throwWhenInvalid(() -> new IllegalStateException(UNAVAILABLE));
        return new ToolResult(tool.name(), answers.reversed().stream()
                .filter(candidate -> userPrompt.contains(candidate.text()))
                .findFirst()
                .map(Answer::argumentsJson)
                .orElseGet(() -> written(tool, userPrompt)));
    }

    private String written(ToolSchema tool, String userPrompt) {
        ObjectNode reply = WrittenReply.forSchema(tool.parametersJson(), WrittenReply.subjectOf(userPrompt));
        filled.forEach((field, value) -> {
            if (reply.has(field)) {
                reply.put(field, value);
            }
        });
        reply.remove(leftOut);
        return reply.toString();
    }

    private record Answer(String text, String argumentsJson) {
    }

    /** One call the model received. */
    public record ReceivedCall(ToolSchema tool, String systemPrompt, String userPrompt) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .valueObject(tool, "tool")
                    .notBlank(systemPrompt, "systemPrompt")
                    .notBlank(userPrompt, "userPrompt");
        }
    }
}
