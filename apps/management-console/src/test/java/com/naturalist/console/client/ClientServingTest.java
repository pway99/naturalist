package com.naturalist.console.client;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The naturalist app's files are served under {@code /app} from {@code naturalist.client.root} (ADR-030): its index
 * for the prefix and for any route of the client, its hashed files cached for good, and nothing for a path the client
 * does not own. On a real port, so the security chain and the container's error dispatch take part.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ClientServingTest {

    private static final Path ROOT = Path.of("target/client-serving-test/client").toAbsolutePath();
    private static final String INDEX = "<!doctype html><title>naturalist app index</title>";
    private static final String ASSET = "console.log('a hashed asset');";
    private static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

    @LocalServerPort
    int port;

    @DynamicPropertySource
    static void clientRoot(DynamicPropertyRegistry registry) {
        try {
            Files.createDirectories(ROOT.resolve("_app/immutable/entry"));
            Files.writeString(ROOT.resolve("index.html"), INDEX);
            Files.writeString(ROOT.resolve("_app/immutable/entry/start.abc123.js"), ASSET);
            Files.writeString(ROOT.resolve("_app/version.json"), "{\"version\":\"1\"}");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        registry.add("naturalist.client.root", ROOT::toString);
    }

    @Test
    void thePrefix_answersTheIndex_toAnAnonymousVisitor_uncached() throws Exception {
        HttpResponse<String> response = get("/app/");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(INDEX);
        assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-cache");
    }

    @Test
    void thePrefixWithoutItsSlash_redirectsToIt() throws Exception {
        HttpResponse<String> response = get("/app");

        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(response.headers().firstValue("Location")).hasValueSatisfying(
                location -> assertThat(location).endsWith("/app/"));
    }

    @Test
    void aDeepLink_answersTheIndex() throws Exception {
        HttpResponse<String> response = get("/app/insects/papilio-troilus");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(INDEX);
    }

    @Test
    void aHashedFile_isServed_andCachedForGood() throws Exception {
        HttpResponse<String> response = get("/app/_app/immutable/entry/start.abc123.js");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(ASSET);
        assertThat(response.headers().firstValue("Cache-Control")).hasValueSatisfying(cache -> assertThat(cache)
                .contains("max-age=31536000").contains("public").contains("immutable"));
    }

    @Test
    void anUnhashedFile_isServed_uncached() throws Exception {
        HttpResponse<String> response = get("/app/_app/version.json");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-cache");
    }

    @Test
    void aMissingHashedFile_isNotFound() throws Exception {
        HttpResponse<String> response = get("/app/_app/immutable/entry/missing.js");

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).doesNotContain(INDEX);
    }

    @Test
    void aMissingFile_isNotFound_notThePage() throws Exception {
        HttpResponse<String> response = get("/app/missing.png");

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).doesNotContain(INDEX);
    }

    @Test
    void aMissingRouteUnderSvelteKitsDirectory_isNotFound() throws Exception {
        HttpResponse<String> response = get("/app/_app/immutable/nothing");

        assertThat(response.statusCode()).isEqualTo(404);
    }

    @Test
    void aPost_neverGetsThePage() throws Exception {
        HttpResponse<String> response = HTTP.send(
                HttpRequest.newBuilder(uri("/app/insects")).POST(HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(response.body()).doesNotContain(INDEX);
    }

    @Test
    void anApiPath_neverGetsThePage() throws Exception {
        HttpResponse<String> response = get("/api/v1/anything");

        assertThat(response.body()).doesNotContain(INDEX);
    }

    @Test
    void aPathThatClimbsOutOfTheRoot_isNotServed() throws Exception {
        HttpResponse<String> response = get("/app/..%2F..%2Fpom.xml");

        assertThat(response.body()).doesNotContain("<project");
    }

    @Test
    void theConsolesOwnStaticFiles_stillServe() throws Exception {
        HttpResponse<String> response = get("/css/naturalist.css");

        assertThat(response.statusCode()).isEqualTo(200);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return HTTP.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}
