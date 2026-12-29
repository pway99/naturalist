package com.naturalist.console;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the artifact a deployment runs: {@code java -jar}, from a directory outside the source tree.
 * Every other test here runs on a plain classpath beside the sources, so none of them can see a jar
 * that starts cleanly and then fails to render. Only reads the standing test database.
 */
class PackagedJarIT {

    private static final Duration STARTUP_LIMIT = Duration.ofSeconds(90);
    private static final String CLIENT_INDEX = "<!doctype html><title>naturalist app from the jar</title>";
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(2))
            .build();

    @TempDir
    static Path workingDirectory;

    private static Process app;
    private static Path output;
    private static int port;

    @BeforeAll
    static void startTheJar() throws Exception {
        try (ServerSocket socket = new ServerSocket(0); ServerSocket management = new ServerSocket(0)) {
            port = socket.getLocalPort();
            managementPort = management.getLocalPort();
        }
        output = workingDirectory.resolve("app.log");
        // The naturalist app's files sit beside the jar, as the image puts them (ADR-030 D6)
        Path client = workingDirectory.resolve("client");
        Files.createDirectories(client.resolve("_app/immutable/entry"));
        Files.writeString(client.resolve("index.html"), CLIENT_INDEX);
        Files.writeString(client.resolve("_app/immutable/entry/start.abc123.js"), "export {};");
        String java = ProcessHandle.current().info().command().orElseThrow();
        app = new ProcessBuilder(List.of(java, "-jar", System.getProperty("packagedJar"),
                "--server.port=" + port,
                "--management.server.port=" + managementPort,
                "--naturalist.admin.username=test-admin",
                "--naturalist.admin.password=not-a-real-secret",
                "--naturalist.vision.provider=none",
                "--naturalist.email.log-only=true",
                "--naturalist.challenge.log-only=true",
                // The purge must never run against the standing test database
                "--naturalist.accounts.purge-cron=-",
                // The release check runs at startup: read the in-process fixture, never ask Zenodo
                "--naturalist.eol.release-feed=fixture",
                "--naturalist.client.root=" + client))
                .directory(workingDirectory.toFile())
                .redirectErrorStream(true)
                .redirectOutput(output.toFile())
                .start();
        awaitListening();
    }

    @AfterAll
    static void stopTheJar() throws Exception {
        if (app != null) {
            app.destroy();
            if (!app.waitFor(10, TimeUnit.SECONDS)) {
                app.destroyForcibly();
            }
        }
    }

    @Test
    void anAppTemplate_renders() throws Exception {
        HttpResponse<String> login = get("/login");

        assertThat(login.statusCode()).as(log()).isEqualTo(200);
        assertThat(login.body()).contains("name=\"username\"");
    }

    @Test
    void aDomainConsoleTemplate_renders() throws Exception {
        HttpResponse<String> orders = get("/insects/orders");

        assertThat(orders.statusCode()).as(log()).isEqualTo(200);
        assertThat(orders.body()).contains("Insect");
    }

    /** The arachnids console renders from the jar against the standing database's arachnid tables. */
    @Test
    void anArachnidPage_renders() throws Exception {
        HttpResponse<String> species = get("/arachnids/misumessus-oblongus");

        assertThat(species.statusCode()).as(log()).isEqualTo(200);
        assertThat(species.body()).contains("Green Crab Spider").contains("Arachnida");
    }

    /** The vertebrates console renders from the jar against the standing database's vertebrate tables, danger first. */
    @Test
    void aVertebratePage_renders() throws Exception {
        HttpResponse<String> species = get("/vertebrates/crotalus-oreganus");

        assertThat(species.statusCode()).as(log()).isEqualTo(200);
        assertThat(species.body()).contains("Northern Pacific rattlesnake").contains("VENOMOUS.").contains("Reptilia");
    }

    /** The shared identify page renders from the jar, for a visitor who is not signed in, as {@code /insects/identify} did. */
    @Test
    void packagedJar_rendersIdentify() throws Exception {
        HttpResponse<String> identify = get("/identify");

        assertThat(identify.statusCode()).as(log()).isEqualTo(200);
        assertThat(identify.body()).contains("name=\"target\"").contains("/identification/examples/");
    }

    /** The EOL browser renders from the jar against the standing database's EOL schemas. */
    @Test
    void anEolTaxonPage_renders() throws Exception {
        HttpResponse<String> page = get("/eol/pages/1045608");

        assertThat(page.statusCode()).as(log()).isEqualTo(200);
        assertThat(page.body()).contains("Apis mellifera").contains("https://eol.org/records/");
    }

    /** The jar serves the naturalist app from the directory beside it: the index at the prefix and for a route. */
    @Test
    void theClient_isServedFromBesideTheJar() throws Exception {
        HttpResponse<String> index = get("/app/");
        HttpResponse<String> deepLink = get("/app/insects/papilio-troilus");

        assertThat(index.statusCode()).as(log()).isEqualTo(200);
        assertThat(index.body()).isEqualTo(CLIENT_INDEX);
        assertThat(deepLink.statusCode()).as(log()).isEqualTo(200);
        assertThat(deepLink.body()).isEqualTo(CLIENT_INDEX);
    }

    @Test
    void theClientsHashedFiles_areCachedForGood() throws Exception {
        HttpResponse<String> asset = get("/app/_app/immutable/entry/start.abc123.js");

        assertThat(asset.statusCode()).as(log()).isEqualTo(200);
        assertThat(asset.headers().firstValue("Cache-Control")).hasValueSatisfying(
                cache -> assertThat(cache).contains("max-age=31536000").contains("immutable"));
    }

    /** A console module missing from the POM's gather-templates would otherwise fail only when a page renders. */
    @Test
    void everyTemplateInTheSourceTree_isInTheJar() throws Exception {
        Path jar = Path.of(System.getProperty("packagedJar"));
        Path projectRoot = jar.resolve("../../../..").normalize();

        long inSource;
        try (Stream<Path> files = Files.walk(projectRoot)) {
            inSource = files.filter(file -> file.toString().endsWith(".jte"))
                    .filter(file -> file.toString().contains("/src/main/jte/"))
                    .filter(file -> !file.toString().contains("/target/"))
                    .filter(file -> !inANestedCheckout(projectRoot, file))
                    .count();
        }
        long inJar;
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            inJar = zip.stream().map(ZipEntry::getName)
                    .filter(name -> name.startsWith("BOOT-INF/classes/gg/jte/generated/precompiled/"))
                    .filter(name -> name.endsWith("Generated.class"))
                    .count();
        }

        assertThat(inSource).isPositive();
        assertThat(inJar).isEqualTo(inSource);
    }

    private static void awaitListening() throws Exception {
        long deadline = System.nanoTime() + STARTUP_LIMIT.toNanos();
        while (System.nanoTime() < deadline) {
            assertThat(app.isAlive()).as(log()).isTrue();
            try {
                get("/login");
                // The management port starts in its own context, after the public one: wait until it serves the
                // scrape, so the management tests never meet a port whose endpoints are not mapped yet (a 404)
                if (getFromPort(managementPort, "/actuator/prometheus").statusCode() == 200) {
                    return;
                }
            } catch (IOException notListeningYet) {
                // not listening yet; try again
            }
            Thread.sleep(250);
        }
        throw new AssertionError("The jar's public and management ports were not both serving after "
                + STARTUP_LIMIT + ": " + log());
    }

    private static HttpResponse<String> get(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(30))
                .GET()
                .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static String log() {
        try {
            List<String> lines = Files.readAllLines(output);
            return String.join("\n", lines.subList(Math.max(0, lines.size() - 40), lines.size()));
        } catch (IOException e) {
            return "no app log: " + e.getMessage();
        }
    }

    private static int managementPort;

    private static HttpResponse<String> getFromPort(int fromPort, String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + fromPort + path))
                .timeout(Duration.ofSeconds(30))
                .GET()
                .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }

    /**
     * Log-only mode reports a turnstile violation at startup, so this counter has a value with no traffic.
     * It only reaches the scrape if Boot's registry joined the global one the kernel emits through. The
     * observer counts only failures (ON_FAILURE), so the one series to expect is the violated one: the
     * name and the outcome are asserted on the same line.
     */
    @Test
    void theManagementPort_servesTheInvariantCounter() throws Exception {
        HttpResponse<String> scrape = getFromPort(managementPort, "/actuator/prometheus");

        assertThat(scrape.statusCode()).as(log()).isEqualTo(200);
        assertThat(scrape.body().lines())
                .as(log())
                .anySatisfy(line -> assertThat(line)
                        .startsWith("naturalist_invariant_check_total{")
                        .contains("name=\"ChallengeConfiguration.challengeVerifier.turnstile\"")
                        .contains("outcome=\"violated\""));
    }

    /** The storage alerts in deploy/prometheus/alerts.yml read these, for the image store's file system. */
    @Test
    void theManagementPort_servesTheImageRootsFreeSpace() throws Exception {
        // The real path, as the jar sees its working directory: a temporary directory may sit behind a link (macOS)
        String imageRoot = "path=\"" + workingDirectory.toRealPath().resolve("data/images") + "\"";

        HttpResponse<String> scrape = getFromPort(managementPort, "/actuator/prometheus");

        assertThat(scrape.statusCode()).as(log()).isEqualTo(200);
        assertThat(scrape.body().lines())
                .anyMatch(line -> line.startsWith("disk_free_bytes{") && line.contains(imageRoot))
                .anyMatch(line -> line.startsWith("disk_total_bytes{") && line.contains(imageRoot));
    }

    @Test
    void thePublicPort_servesNoMetrics() throws Exception {
        HttpResponse<String> scrape = get("/actuator/prometheus");

        assertThat(scrape.statusCode()).as(log()).isNotEqualTo(200);
        assertThat(scrape.body()).doesNotContain("naturalist_invariant_check");
    }

    /**
     * Search reads the live tables. The in-memory catalog indexes them once, at startup, so an organism identified
     * while the app ran was not found until the next restart; it is for tests, and stays out of the deployable.
     */
    @Test
    void thePostgresCatalog_isTheOnlyOneInTheJar() throws Exception {
        try (ZipFile zip = new ZipFile(System.getProperty("packagedJar"))) {
            assertThat(zip.stream().map(ZipEntry::getName))
                    .anyMatch(name -> name.startsWith("BOOT-INF/lib/catalog-rdbms-"))
                    .noneMatch(name -> name.startsWith("BOOT-INF/lib/catalog-inmem-"));
        }
    }

    /**
     * framework-test ships for TestEntitySource (see the POM), but the test graph's subclass proxies never run in
     * the app, so the library that generates them stays out of the deployable.
     */
    @Test
    void theTestGraphLibrary_isNotInTheJar() throws Exception {
        try (ZipFile zip = new ZipFile(System.getProperty("packagedJar"))) {
            assertThat(zip.stream().map(ZipEntry::getName).filter(name -> name.startsWith("BOOT-INF/lib/byte-buddy")))
                    .isEmpty();
        }
    }

    /**
     * A checkout inside this one, such as a git worktree under {@code .claude/worktrees/}, holds its own copy of every
     * template, so it is not part of this source tree. A {@code .git} file or directory below the root marks one.
     */
    private static boolean inANestedCheckout(Path projectRoot, Path file) {
        for (Path directory = file.getParent(); directory != null && !directory.equals(projectRoot);
             directory = directory.getParent()) {
            if (Files.exists(directory.resolve(".git"))) {
                return true;
            }
        }
        return false;
    }
}
