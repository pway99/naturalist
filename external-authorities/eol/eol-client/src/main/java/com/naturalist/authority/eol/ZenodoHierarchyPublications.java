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
 * (ADR-029, {@code zenodo.org:443}). The check runs on a schedule and no visitor waits on it, so the
 * {@value #STRATEGY} timeout is of the kernel's {@code BACKGROUND} class (ceiling 60 s, Pat's ruling on PL-30,
 * 2026-12-10): a connect timeout of {@code 5 s} and a request timeout of {@code 10 s}, as the design brief asked,
 * inside it. No retry: the watch runs once a day, and the next run is the retry; a timeout answers {@code UNKNOWN}.
 * Any failure throws; the caller ({@code ReleaseWatch}) degrades.
 */
@Resilient(name = ZenodoHierarchyPublications.STRATEGY)
public final class ZenodoHierarchyPublications implements EolHierarchyPublications {

    /** The resilience strategy the composition root must register. */
    public static final String STRATEGY = "eol.hierarchy.publications";

    /** Where the DH is published. */
    public static final URI ZENODO = URI.create("https://zenodo.org");

    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);

    private static final Observer observer = Observer.forClass(ZenodoHierarchyPublications.class);

    private final HttpClient http;
    private final URI baseUrl;
    private final Resilience resilience;
    private final Duration requestTimeout;

    public ZenodoHierarchyPublications(URI baseUrl, Resilience resilience) {
        this(baseUrl, resilience, CONNECT_TIMEOUT, REQUEST_TIMEOUT);
    }

    /** With shorter timeouts, so a test need not wait ten seconds for a slow server. */
    ZenodoHierarchyPublications(URI baseUrl, Resilience resilience, Duration connectTimeout, Duration requestTimeout) {
        this.baseUrl = Objects.requireNonNull(baseUrl, "baseUrl");
        this.resilience = Objects.requireNonNull(resilience, "resilience");
        this.requestTimeout = Objects.requireNonNull(requestTimeout, "requestTimeout");
        this.http = HttpClient.newBuilder()
                .connectTimeout(Objects.requireNonNull(connectTimeout, "connectTimeout"))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Override
    public PublishedRelease latest(String zenodoRecord) {
        MethodObserver methodObserver = observer.forMethod("latest");
        methodObserver.arguments(i -> i.isTrue(PublishedRelease.isRecordId(zenodoRecord), "zenodoRecord"))
                .throwWhenInvalid();
        HttpRequest request = HttpRequest.newBuilder(baseUrl.resolve("/api/records/" + zenodoRecord + "/versions/latest"))
                .timeout(requestTimeout)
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
