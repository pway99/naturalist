package com.naturalist.restapi;

import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The client's TypeScript types, written from the API's OpenAPI document (ADR-030 D5): one type for each schema, and
 * {@code Routes}, what each route takes and answers.
 *
 * <p>It knows only what the document uses today. Anything else is refused with the place it was found, never guessed
 * at, so a read model or a route of a new shape fails {@link OpenApiDocumentTest} until it is taught here.
 */
final class TypeScriptTypes {

    private static final String SCHEMAS = "#/components/schemas/";

    private static final String PROBLEM = SCHEMAS + "ProblemDetail";

    private final JsonNode schemas;

    private TypeScriptTypes(JsonNode schemas) {
        this.schemas = schemas;
    }

    static String of(JsonNode document) {
        TypeScriptTypes types = new TypeScriptTypes(document.path("components").path("schemas"));
        StringBuilder text = new StringBuilder("""
                // Written by OpenApiDocumentTest (apps/naturalist-rest-api) from the API's read models. Do not edit.
                """);
        types.schemas.properties().forEach(schema -> text.append("\nexport type ").append(schema.getKey())
                .append(" = ").append(types.named(schema.getValue(), schema.getKey())).append(";\n"));
        text.append("\n/** What each route takes and answers. */\nexport type Routes = {\n");
        document.path("paths").properties()
                .forEach(path -> text.append(types.route(path.getValue(), path.getKey())));
        return text.append("};\n").toString();
    }

    /** A schema of its own: an object, one property to a line. */
    private String named(JsonNode schema, String place) {
        allowOnly(schema, place, "type", "properties", "required");
        if (!"object".equals(schema.path("type").asString()) || !schema.has("properties")) {
            throw unknown(schema, place);
        }
        Set<String> required = new HashSet<>();
        schema.path("required").values().forEach(name -> required.add(name.asString()));
        StringBuilder text = new StringBuilder("{\n");
        schema.path("properties").properties().forEach(property -> text.append('\t')
                .append(member(property.getKey(), required.contains(property.getKey()),
                        type(property.getValue(), place + "." + property.getKey())))
                .append(";\n"));
        return text.append('}').toString();
    }

    private String type(JsonNode schema, String place) {
        if (schema.has("$ref")) {
            allowOnly(schema, place, "$ref");
            return reference(schema, place);
        }
        if (schema.has("oneOf")) {
            allowOnly(schema, place, "oneOf");
            return union(schema.path("oneOf").values().stream().map(option -> type(option, place)).toList());
        }
        if (schema.path("type").isArray()) {
            allowOnly(schema, place, "type", "format", "enum");
            return union(schema.path("type").values().stream()
                    .map(name -> primitive(name.asString(), schema, place)).toList());
        }
        return switch (schema.path("type").asString("")) {
            case "array" -> {
                allowOnly(schema, place, "type", "items");
                String item = type(schema.path("items"), place + "[]");
                yield (item.contains(" | ") ? "(" + item + ")" : item) + "[]";
            }
            case "object" -> {
                allowOnly(schema, place, "type", "additionalProperties");
                JsonNode value = schema.path("additionalProperties");
                if (!value.isObject()) {
                    throw unknown(schema, place);
                }
                yield "Record<string, " + (value.isEmpty() ? "unknown" : type(value, place + "{}")) + ">";
            }
            default -> {
                allowOnly(schema, place, "type", "format", "enum");
                yield primitive(schema.path("type").asString(""), schema, place);
            }
        };
    }

    private String reference(JsonNode schema, String place) {
        String reference = schema.path("$ref").asString();
        String name = reference.substring(reference.lastIndexOf('/') + 1);
        if (!reference.equals(SCHEMAS + name) || !schemas.has(name)) {
            throw unknown(schema, place);
        }
        return name;
    }

    private static String primitive(String name, JsonNode schema, String place) {
        if (schema.has("enum") && !Set.of("string", "null").contains(name)) {
            throw unknown(schema, place);
        }
        return switch (name) {
            case "string" -> schema.has("enum") ? words(schema.path("enum"), place) : name;
            case "boolean", "null" -> name;
            case "integer", "number" -> "number";
            default -> throw unknown(schema, place);
        };
    }

    /** The words a string may be, each a type of its own. */
    private static String words(JsonNode words, String place) {
        if (words.isEmpty() || !words.values().stream().allMatch(JsonNode::isString)) {
            throw unknown(words, place);
        }
        return union(words.values().stream().map(word -> "'" + word.asString() + "'").toList());
    }

    private String route(JsonNode item, String path) {
        allowOnly(item, path, "get");
        JsonNode operation = item.path("get");
        allowOnly(operation, path, "operationId", "tags", "parameters", "responses");
        return "\t'" + path + "': {\n\t\ttakes: " + takes(operation.path("parameters"), path)
                + ";\n\t\tanswer: " + answer(operation.path("responses"), path) + ";\n\t};\n";
    }

    private String takes(JsonNode parameters, String path) {
        Map<String, List<String>> members = new LinkedHashMap<>();
        for (JsonNode parameter : parameters.values()) {
            String name = parameter.path("name").asString();
            String place = path + " " + name;
            allowOnly(parameter, place, "in", "name", "required", "schema");
            String in = parameter.path("in").asString();
            if (!Set.of("path", "query").contains(in)) {
                throw unknown(parameter, place);
            }
            members.computeIfAbsent(in, key -> new ArrayList<>()).add(member(name,
                    parameter.path("required").asBoolean(false), parameterType(parameter.path("schema"), place)));
        }
        if (members.isEmpty()) {
            return "Record<never, never>";
        }
        List<String> places = new ArrayList<>();
        members.forEach((in, names) -> places.add(in + ": { " + String.join("; ", names) + " }"));
        return "{ " + String.join("; ", places) + " }";
    }

    /** The server applies a parameter's default, so the client's type does not carry it. */
    private String parameterType(JsonNode schema, String place) {
        allowOnly(schema, place, "type", "format", "default");
        JsonNode names = schema.path("type");
        return names.isArray()
                ? union(names.values().stream().map(name -> primitive(name.asString(), schema, place)).toList())
                : primitive(names.asString(""), schema, place);
    }

    /** The answer of a 200. Every other status answers a problem, which the client's one door reads. */
    private String answer(JsonNode responses, String path) {
        responses.properties().stream().filter(response -> !"200".equals(response.getKey())).forEach(response -> {
            JsonNode problem = response.getValue().path("content").path("application/problem+json").path("schema");
            if (!PROBLEM.equals(problem.path("$ref").asString(""))) {
                throw unknown(response.getValue(), path + " " + response.getKey());
            }
        });
        JsonNode content = responses.path("200").path("content");
        allowOnly(content, path + " 200", "application/json");
        return type(content.path("application/json").path("schema"), path + " 200");
    }

    private static String member(String name, boolean required, String type) {
        String key = name.matches("[A-Za-z_$][\\w$]*") ? name : "'" + name + "'";
        return key + (required ? ": " : "?: ") + type;
    }

    private static String union(List<String> types) {
        return String.join(" | ", types);
    }

    private static void allowOnly(JsonNode node, String place, String... keys) {
        if (!node.isObject() || !Set.of(keys).containsAll(node.propertyNames())) {
            throw unknown(node, place);
        }
    }

    private static IllegalArgumentException unknown(JsonNode node, String place) {
        return new IllegalArgumentException(
                "TypeScriptTypes does not know how to write " + place + ": " + node + ". Teach it this shape.");
    }
}
