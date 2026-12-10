package com.naturalist.authority.eol;

import com.naturalist.authority.eol.hierarchy.PublishedRelease;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.ResilienceConfig;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ZenodoHierarchyPublicationsTest {

    private HttpServer server;
    private URI baseUrl;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.start();
        baseUrl = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void latest_readsTheVersionsLatestAnswer() {
        String body = ZenodoRecordReaderTest.fixture("zenodo-versions-latest-18341714.json");
        server.createContext("/api/records/18341714/versions/latest", exchange -> respond(exchange, 200, body));

        PublishedRelease release = new ZenodoHierarchyPublications(baseUrl, Resilience.noOp()).latest("18341714");

        assertThat(release.zenodoRecord()).isEqualTo("18341714");
        assertThat(release.version()).isEqualTo("3.2");
        assertThat(release.archiveMd5()).isEqualTo("e53a374ec9bfd8377923c4bbc4e92ac8");
    }

    @Test
    void latest_followsTheRedirectZenodoAnswersWith() {
        String body = ZenodoRecordReaderTest.fixture("zenodo-versions-latest-18341714.json");
        server.createContext("/api/records/18341629/versions/latest", exchange -> {
            exchange.getResponseHeaders().add("Location", baseUrl + "/api/records/18341714");
            respond(exchange, 301, "{\"status\": 301, \"message\": \"Redirecting...\"}");
        });
        server.createContext("/api/records/18341714", exchange -> respond(exchange, 200, body));

        PublishedRelease release = new ZenodoHierarchyPublications(baseUrl, Resilience.noOp()).latest("18341629");

        assertThat(release.zenodoRecord()).isEqualTo("18341714");
    }

    @Test
    void latest_serverError_throwsWithTheStatus() {
        server.createContext("/api/records/18341714/versions/latest", exchange -> respond(exchange, 500, "{}"));

        ZenodoHierarchyPublications publications = new ZenodoHierarchyPublications(baseUrl, Resilience.noOp());

        assertThatThrownBy(() -> publications.latest("18341714"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("500");
    }

    @Test
    void latest_slowAnswer_throwsOnceTheRequestTimeoutPasses() {
        server.createContext("/api/records/18341714/versions/latest", exchange -> {
            try {
                Thread.sleep(3_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            respond(exchange, 200, "{}");
        });

        ZenodoHierarchyPublications publications = new ZenodoHierarchyPublications(
                baseUrl, Resilience.noOp(), Duration.ofSeconds(1), Duration.ofMillis(500));
        long started = System.nanoTime();

        assertThatThrownBy(() -> publications.latest("18341714"))
                .hasRootCauseInstanceOf(HttpTimeoutException.class);
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThanOrEqualTo(Duration.ofMillis(2_000));
    }

    @Test
    void timeouts_areTheBriefsAndStayWithinTheBackgroundCeiling() {
        assertThat(ZenodoHierarchyPublications.CONNECT_TIMEOUT).isEqualTo(Duration.ofSeconds(5));
        assertThat(ZenodoHierarchyPublications.REQUEST_TIMEOUT).isEqualTo(Duration.ofSeconds(10));
        assertThat(ZenodoHierarchyPublications.CONNECT_TIMEOUT.plus(ZenodoHierarchyPublications.REQUEST_TIMEOUT))
                .isLessThanOrEqualTo(ResilienceConfig.MAX_BACKGROUND_TIMEOUT);
    }

    @Test
    void latest_recordThatIsNotAnId_isRefused() {
        ZenodoHierarchyPublications publications = new ZenodoHierarchyPublications(baseUrl, Resilience.noOp());

        assertThatThrownBy(() -> publications.latest("../admin"))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("zenodoRecord");
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
