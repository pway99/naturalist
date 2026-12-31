package com.naturalist.restapi;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TypeScriptTypesTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final String RESPONSES = """
            {"200": {"content": {"application/json": {"schema": {"$ref": "#/components/schemas/Photo"}}}},
             "default": {"content": {"application/problem+json":
                 {"schema": {"$ref": "#/components/schemas/ProblemDetail"}}}}}""";

    @ParameterizedTest
    @CsvSource(delimiterString = "=>", quoteCharacter = '`', textBlock = """
            {"type": "string"}                                                    => string
            {"type": "string", "format": "uuid"}                                  => string
            {"type": "boolean"}                                                   => boolean
            {"type": "integer", "format": "int32"}                                => number
            {"type": "number"}                                                    => number
            {"type": ["string", "null"]}                                          => string | null
            {"type": "string", "enum": ["insect", "garden-program"]}              => 'insect' | 'garden-program'
            {"type": ["string", "null"], "enum": ["insect", "plant"]}             => 'insect' | 'plant' | null
            {"$ref": "#/components/schemas/Photo"}                                => Photo
            {"oneOf": [{"$ref": "#/components/schemas/Photo"}, {"type": "null"}]} => Photo | null
            {"type": "array", "items": {"type": "string"}}                        => string[]
            {"type": "array", "items": {"type": ["string", "null"]}}              => (string | null)[]
            {"type": "object", "additionalProperties": {}}                        => Record<string, unknown>
            {"type": "object", "additionalProperties": {"type": "integer"}}       => Record<string, number>
            """)
    void aPropertyTakesItsSchemasType(String schema, String type) {
        assertThat(subject("""
                {"type": "object", "required": ["it"], "properties": {"it": %s}}""".formatted(schema)))
                .contains("export type Subject = {\n\tit: " + type + ";\n};\n");
    }

    @Test
    void aPropertyThatIsNotRequiredMayBeMissing() {
        assertThat(subject("""
                {"type": "object", "required": ["id"],
                 "properties": {"id": {"type": "string"}, "note": {"type": "string"}}}"""))
                .contains("export type Subject = {\n\tid: string;\n\tnote?: string;\n};\n");
    }

    @Test
    void aPropertyThatIsNoIdentifierIsQuoted() {
        assertThat(subject("""
                {"type": "object", "properties": {"in-flight": {"type": "boolean"}}}"""))
                .contains("\t'in-flight'?: boolean;\n");
    }

    @Test
    void aRouteSaysWhatItTakesAndAnswers() {
        assertThat(route("""
                {"get": {"parameters": [
                    {"in": "path", "name": "slug", "required": true, "schema": {"type": "string"}},
                    {"in": "query", "name": "page", "required": false, "schema": {"type": "integer", "default": 0}}],
                 "responses": RESPONSES}}"""))
                .contains("""
                        export type Routes = {
                        \t'/api/v1/it': {
                        \t\ttakes: { path: { slug: string }; query: { page?: number } };
                        \t\tanswer: Photo;
                        \t};
                        };
                        """);
    }

    @Test
    void aRouteWithoutParametersTakesNothing() {
        assertThat(route("""
                {"get": {"responses": RESPONSES}}"""))
                .contains("\t\ttakes: Record<never, never>;\n");
    }

    /** A type the generator would have to guess at stops the build instead. */
    @ParameterizedTest
    @ValueSource(strings = {
            """
                    {"type": "integer", "enum": [1]}""",
            """
                    {"type": "string", "enum": []}""",
            """
                    {"type": "string", "enum": ["A", 1]}""",
            """
                    {"type": "date"}""",
            """
                    {"$ref": "#/components/schemas/Missing"}""",
            """
                    {"$ref": "#/components/schemas/Photo", "type": "null"}""",
            """
                    {"oneOf": [{"type": "null"}], "type": "string"}""",
            """
                    {"type": "array"}""",
            """
                    {"type": "object"}""",
            """
                    {"type": "object", "properties": {}, "additionalProperties": {}}""",
            """
                    {"properties": {}}""",
            "{}"})
    void aSchemaItDoesNotKnowIsRefusedByPlace(String schema) {
        assertThatThrownBy(() -> subject("""
                {"type": "object", "properties": {"it": %s}}""".formatted(schema)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Subject.it");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            """
                    {"post": {"responses": RESPONSES}}""",
            """
                    {"get": {"requestBody": {}, "responses": RESPONSES}}""",
            """
                    {"get": {"parameters": [{"in": "header", "name": "X-It", "schema": {"type": "string"}}],
                     "responses": RESPONSES}}""",
            """
                    {"get": {"parameters": [{"in": "query", "name": "ids",
                     "schema": {"type": "array", "items": {"type": "string"}}}], "responses": RESPONSES}}""",
            """
                    {"get": {"responses": {}}}""",
            """
                    {"get": {"responses": {"200": {"content": {"text/plain": {"schema": {"type": "string"}}}}}}}""",
            """
                    {"get": {"responses": {
                     "200": {"content": {"application/json": {"schema": {"type": "string"}}}},
                     "404": {"content": {"application/json": {"schema": {"type": "string"}}}}}}}"""})
    void aRouteItDoesNotKnowIsRefusedByPlace(String item) {
        assertThatThrownBy(() -> route(item))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("/api/v1/it");
    }

    private static String subject(String schema) {
        return typesOf("{}", schema);
    }

    private static String route(String item) {
        return typesOf("{\"/api/v1/it\": " + item.replace("RESPONSES", RESPONSES) + "}",
                "{\"type\": \"object\", \"properties\": {}}");
    }

    private static String typesOf(String paths, String subject) {
        return TypeScriptTypes.of(JSON.readTree("""
                {"paths": %s, "components": {"schemas": {
                    "Photo": {"type": "object", "properties": {}},
                    "ProblemDetail": {"type": "object", "properties": {}},
                    "Subject": %s}}}""".formatted(paths, subject)));
    }
}
