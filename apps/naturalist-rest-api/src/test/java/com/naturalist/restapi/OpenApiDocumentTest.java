package com.naturalist.restapi;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * The API's OpenAPI document, committed beside the client that generates its types from it (ADR-030 D5), is the one
 * this module describes. When a route or a read model changes, this fails until the file is rewritten:
 *
 * <pre>mvn -pl apps/naturalist-rest-api test -Dtest=OpenApiDocumentTest -Dnaturalist.openapi.write=true</pre>
 *
 * <p>CI never sets the switch, so a stale document fails the build in the PR that made it stale.
 */
@SpringBootTest(classes = ApiTestApplication.class, properties = "springdoc.api-docs.enabled=true")
class OpenApiDocumentTest {

    /** The committed document, from this module's directory (Surefire's working directory). */
    private static final Path DOCUMENT = Path.of("..", "naturalist-app", "openapi", "naturalist-api.json");

    private static final JsonMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    @Autowired
    WebApplicationContext context;

    @Test
    void document_isCurrent() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
        String served = mockMvc.perform(get("/v3/api-docs/" + OpenApiConfiguration.GROUP)).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        String document = JSON.writeValueAsString(sorted(JSON.readValue(served, Object.class))) + "\n";

        if (Boolean.getBoolean("naturalist.openapi.write")) {
            Files.createDirectories(DOCUMENT.getParent());
            Files.writeString(DOCUMENT, document, StandardCharsets.UTF_8);
        }
        assertThat(DOCUMENT).as("the committed OpenAPI document; rewrite it with -Dnaturalist.openapi.write=true")
                .exists();
        assertThat(Files.readString(DOCUMENT, StandardCharsets.UTF_8))
                .as("the committed OpenAPI document is stale; rewrite it with -Dnaturalist.openapi.write=true")
                .isEqualTo(document);
    }

    /** Every object's keys in order, at every depth, so the file does not change when nothing in it did. */
    private static Object sorted(Object node) {
        if (node instanceof Map<?, ?> map) {
            Map<String, Object> ordered = new TreeMap<>();
            map.forEach((key, value) -> ordered.put(String.valueOf(key), sorted(value)));
            return ordered;
        }
        if (node instanceof List<?> list) {
            List<Object> items = new ArrayList<>();
            list.forEach(item -> items.add(sorted(item)));
            return items;
        }
        return node;
    }
}
