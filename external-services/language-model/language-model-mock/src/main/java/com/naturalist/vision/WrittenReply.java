package com.naturalist.vision;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.Map;

/**
 * The reply the language model's mocks generate for a request: every field the tool's schema asks for, of the type it
 * asks for. A field with a list of allowed values gets the first, a text field names the subject and the field
 * ({@link #text}), a list gets one element, a number its minimum, and a field that may be null is null.
 */
public final class WrittenReply {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;
    private static final Observer observer = Observer.forClass(WrittenReply.class);

    private WrittenReply() {
    }

    /** What the prompt is about: its first line, after the label when it has one ("Taxon: Quercus" is Quercus). */
    public static String subjectOf(String userPrompt) {
        observer.arguments("subjectOf", i -> i
                .notBlank(userPrompt, "userPrompt"))
                .throwWhenInvalid();
        String firstLine = userPrompt.strip().lines().findFirst().orElseThrow();
        return firstLine.substring(firstLine.indexOf(": ") < 0 ? 0 : firstLine.indexOf(": ") + 2).strip();
    }

    /** The text generated for {@code field} about {@code subject}. */
    public static String text(String subject, String field) {
        observer.arguments("text", i -> i
                .notBlank(subject, "subject")
                .notBlank(field, "field"))
                .throwWhenInvalid();
        return subject + ": " + field;
    }

    /** A reply about {@code subject} with every field {@code parametersJson} asks for. */
    public static ObjectNode forSchema(String parametersJson, String subject) {
        MethodObserver methodObserver = observer.forMethod("forSchema");
        methodObserver.arguments(i -> i
                .notBlank(parametersJson, "parametersJson")
                .notBlank(subject, "subject"))
                .throwWhenInvalid();
        try {
            return object(MAPPER.readTree(parametersJson), subject);
        } catch (JsonProcessingException e) {
            methodObserver.noticeError("jsonParse", e, Handling.WRAPPED);
            throw new IllegalStateException("The tool's schema is not JSON", e);
        }
    }

    private static ObjectNode object(JsonNode schema, String subject) {
        ObjectNode reply = NODES.objectNode();
        for (Map.Entry<String, JsonNode> property : schema.path("properties").properties()) {
            reply.set(property.getKey(), value(property.getKey(), property.getValue(), subject));
        }
        return reply;
    }

    private static JsonNode value(String field, JsonNode schema, String subject) {
        if (schema.path("enum").isArray()) {
            return schema.get("enum").get(0);
        }
        if (allowsNull(schema)) {
            return NODES.nullNode();
        }
        String type = schema.path("type").asText();
        return switch (type) {
            case "string" -> NODES.textNode(text(subject, field));
            case "array" -> NODES.arrayNode().add(value(field, schema.path("items"), subject));
            case "object" -> object(schema, subject);
            case "boolean" -> NODES.booleanNode(false);
            case "integer", "number" -> schema.has("minimum") ? schema.get("minimum") : NODES.numberNode(0);
            default -> {
                observer.refused("value", "knownFieldType")
                        .throwWhenInvalid();
                throw new IllegalStateException("The schema's field " + field + " has no type the mock can write: " + type);
            }
        };
    }

    private static boolean allowsNull(JsonNode schema) {
        for (JsonNode type : schema.path("type")) {
            if ("null".equals(type.asText())) {
                return true;
            }
        }
        return false;
    }
}
