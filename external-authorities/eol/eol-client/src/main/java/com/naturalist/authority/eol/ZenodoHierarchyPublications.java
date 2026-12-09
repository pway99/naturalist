package com.naturalist.authority.eol;

import com.naturalist.authority.eol.hierarchy.EolHierarchyPublications;
import com.naturalist.authority.eol.hierarchy.PublishedRelease;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.Resilient;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Objects;

/**
 * {@link EolHierarchyPublications} over Zenodo's records API, on the JDK HTTP client:
 * {@code GET <base>/api/records/<record>/versions/latest}, which Zenodo answers with a redirect to the newest
 * record of the concept. The request carries nothing of ours, only the public record id.
 *
 * <p>The client uses the default proxy selector, so {@code https.proxyHost} sends it through the egress proxy
 * (ADR-029, {@code zenodo.org:443}). Connect timeout {@code 1 s} and request timeout {@code 1.5 s}, inside the
 * {@value #STRATEGY} timeout of {@code 2 s}, the kernel's request-path ceiling, and no retry: the watch runs once a
 * day, and the next run is the retry. This deviates from the design brief's 5 s connect and 10 s request timeouts
 * (coordinator ruling, 2026-12-09); a timeout answers {@code UNKNOWN}. Any failure throws; the caller
 * ({@code ReleaseWatch}) degrades.
 */
@Resilient(name = ZenodoHierarchyPublications.STRATEGY)
public final class ZenodoHierarchyPublications implements EolHierarchyPublications {

    /** The resilience strategy the composition root must register. */
    public static final String STRATEGY = "eol.hierarchy.publications";

    /** Where the DH is published. */
    public static final URI ZENODO = URI.create("https://zenodo.org");

    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(1);
    static final Duration REQUEST_TIMEOUT = Duration.ofMillis(1_500);

    private static final Observer observer = Observer.forClass(ZenodoHierarchyPublications.class);

    private final HttpClient http;
    private final URI baseUrl;
    private final Resilience resilience;

    public ZenodoHierarchyPublications(URI baseUrl, Resilience resilience) {
        this.baseUrl = Objects.requireNonNull(baseUrl, "baseUrl");
        this.resilience = Objects.requireNonNull(resilience, "resilience");
        this.http = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Override
    public PublishedRelease latest(String zenodoRecord) {
        MethodObserver methodObserver = observer.forMethod("latest");
        methodObserver.arguments(i -> i.isTrue(PublishedRelease.isRecordId(zenodoRecord), "zenodoRecord"))
                .throwWhenInvalid();
        HttpRequest request = HttpRequest.newBuilder(baseUrl.resolve("/api/records/" + zenodoRecord + "/versions/latest"))
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/json")
                .GET()
                .build();
        HttpResponse<String> response = resilience.timeout(STRATEGY).execute(() -> send(request));
        int status = response.statusCode();
        methodObserver.state(i -> i.isTrue(status == 200, "statusOk"))
                .throwWhenInvalid(() -> new IllegalStateException("Zenodo answered status " + status));
        return ZenodoRecordReader.read(response.body());
    }

    private HttpResponse<String> send(HttpRequest request) {
        MethodObserver methodObserver = observer.forMethod("send");
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            methodObserver.noticeError("httpGet", e, Handling.WRAPPED);
            throw new UncheckedIOException("Zenodo could not be reached", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            methodObserver.noticeError("httpGet", e, Handling.WRAPPED);
            throw new IllegalStateException("interrupted while asking Zenodo", e);
        }
    }
}
