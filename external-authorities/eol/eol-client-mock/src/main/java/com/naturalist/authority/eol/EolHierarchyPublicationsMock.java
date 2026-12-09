package com.naturalist.authority.eol;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.authority.eol.hierarchy.EolHierarchyPublications;
import com.naturalist.authority.eol.hierarchy.PublishedRelease;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.ResilienceExempt;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.LocalDate;

/**
 * Fixture {@link EolHierarchyPublications}: answers every record with DH 3.2 (Zenodo record 18341714), read from
 * {@value #FIXTURE}, as Zenodo's {@code versions/latest} answered it on 2026-12-08. Stands in for
 * {@code ZenodoHierarchyPublications}: the console wires it when {@code naturalist.eol.release-feed} is
 * {@code fixture} (its app tests), and eol-core's test context provides it. Not a {@code @MockDomainService}: the
 * property, not the classpath, chooses the feed. It never leaves the process.
 */
@ResilienceExempt(reason = "in-memory fixture feed; performs no I/O beyond its own classpath resource")
public final class EolHierarchyPublicationsMock implements EolHierarchyPublications {

    static final String FIXTURE = "/eol/zenodo-latest-18341714.json";

    private static final Observer observer = Observer.forClass(EolHierarchyPublicationsMock.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final PublishedRelease latest;

    public EolHierarchyPublicationsMock() {
        this.latest = load();
    }

    @Override
    public PublishedRelease latest(String zenodoRecord) {
        observer.arguments("latest", i -> i.isTrue(PublishedRelease.isRecordId(zenodoRecord), "zenodoRecord"))
                .throwWhenInvalid();
        return latest;
    }

    private static PublishedRelease load() {
        MethodObserver methodObserver = observer.forMethod("load");
        try (InputStream in = EolHierarchyPublicationsMock.class.getResourceAsStream(FIXTURE)) {
            methodObserver.state(i -> i.notNull(in, "fixture")).throwWhenInvalid();
            JsonNode node = JSON.readTree(in);
            return PublishedRelease.of(node.path("zenodoRecord").textValue(), node.path("title").textValue(),
                    LocalDate.parse(node.path("published").asText()), node.path("archiveName").textValue(),
                    node.path("archiveMd5").textValue(), node.path("archiveSize").longValue());
        } catch (IOException e) {
            methodObserver.noticeError("fileRead", e, Handling.WRAPPED);
            throw new UncheckedIOException("cannot read " + FIXTURE, e);
        }
    }
}
