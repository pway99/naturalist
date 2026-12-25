package com.naturalist.console.eol;

import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery.ReleaseStatusQuery;
import com.naturalist.authority.eol.hierarchy.EolHierarchyRelease;
import com.naturalist.authority.eol.hierarchy.EolReleaseStatus;
import com.naturalist.authority.eol.hierarchy.EolReleaseStatus.Verdict;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Metric;
import com.naturalist.observability.Observer;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The release watch's gauges, read off {@link ReleaseStatusQuery#status()} at each scrape, so they never ask Zenodo:
 * <ul>
 *   <li>{@code eol.hierarchy.release.newer}: 1 when a higher version is published ({@code NEWER_VERSION}), else 0;</li>
 *   <li>{@code eol.hierarchy.release.upload}: 1 when another upload of the same or a lower version is published
 *       ({@code NEW_UPLOAD}), else 0;</li>
 *   <li>{@code eol.hierarchy.release.last_success}: epoch seconds of the last successful check, {@code NaN} before the
 *       first;</li>
 *   <li>{@code eol.hierarchy.release.live}: 1 on the series tagged with the live release's {@code version} and
 *       {@code zenodo_record}, 0 on a release that was live earlier; tagged {@code none} while no release is
 *       imported. A series is registered the first time a read sees its release live.</li>
 * </ul>
 * The live release is the one known at the last check: after {@code eol-importer promote} it changes at the next check.
 * A status that fails its own invariants answers {@code NaN} on every gauge, registers no series, and is observed.
 * Each gauge reads the status once, so one gauge never mixes two snapshots; two gauges of one scrape may.
 * The newest instance owns the gauges (a test JVM builds one per Spring context), and holds them only while it lives.
 */
@Component
class EolReleaseMetrics {

    private static final Observer observer = Observer.forClass(EolReleaseMetrics.class);
    private static final String NONE = "none";

    private final ReleaseStatusQuery query;
    private final Set<String> liveSeries = new LinkedHashSet<>();

    EolReleaseMetrics(ReleaseStatusQuery query) {
        this.query = query;
        Metric.gauge("eol.hierarchy.release.newer").replaceGauge(this, EolReleaseMetrics::newer);
        Metric.gauge("eol.hierarchy.release.upload").replaceGauge(this, EolReleaseMetrics::upload);
        Metric.gauge("eol.hierarchy.release.last_success").replaceGauge(this, EolReleaseMetrics::lastSuccess);
        syncLive(read(observer.forMethod("constructor")));
    }

    double newer() {
        EolReleaseStatus status = read(observer.forMethod("newer"));
        syncLive(status);
        return status == null ? Double.NaN : status.verdict() == Verdict.NEWER_VERSION ? 1.0 : 0.0;
    }

    double upload() {
        EolReleaseStatus status = read(observer.forMethod("upload"));
        syncLive(status);
        return status == null ? Double.NaN : status.verdict() == Verdict.NEW_UPLOAD ? 1.0 : 0.0;
    }

    double lastSuccess() {
        EolReleaseStatus status = read(observer.forMethod("lastSuccess"));
        syncLive(status);
        if (status == null) {
            return Double.NaN;
        }
        Instant at = status.lastSuccessAt();
        return at == null ? Double.NaN : at.getEpochSecond();
    }

    double live(String version, String zenodoRecord) {
        MethodObserver methodObserver = observer.forMethod("live");
        boolean badArguments = methodObserver
                .arguments(i -> i
                        .notNull(version, "version")
                        .notNull(zenodoRecord, "zenodoRecord"))
                .observe(Level.WARN)
                .isNotValid();
        if (badArguments) {
            return Double.NaN;
        }
        EolReleaseStatus status = read(methodObserver);
        if (status == null) {
            return Double.NaN;
        }
        EolHierarchyRelease live = status.live();
        boolean matches = live == null
                ? NONE.equals(version)
                : live.version().equals(version) && live.zenodoRecord().equals(zenodoRecord);
        return matches ? 1.0 : 0.0;
    }

    /** The {@code version/zenodoRecord} keys of the live series registered so far. */
    synchronized Set<String> liveSeries() {
        return Set.copyOf(liveSeries);
    }

    /** The current status, or null (observed at WARN) when it fails its own invariants. */
    private EolReleaseStatus read(MethodObserver methodObserver) {
        EolReleaseStatus status = query.status();
        boolean invalid = methodObserver
                .state(s -> s.readModel(status, "status"))
                .observe(Level.WARN)
                .isNotValid();
        return invalid ? null : status;
    }

    /** Registers the {@code live} series for the status's live release (or {@code none}) the first time it is seen. */
    private synchronized void syncLive(EolReleaseStatus status) {
        if (status == null) {
            return;
        }
        EolHierarchyRelease live = status.live();
        String version = live == null ? NONE : live.version();
        String zenodoRecord = live == null ? NONE : live.zenodoRecord();
        if (liveSeries.add(version + "/" + zenodoRecord)) {
            Metric.gauge("eol.hierarchy.release.live")
                    .tag("version", version).tag("zenodo_record", zenodoRecord)
                    .replaceGauge(this, metrics -> metrics.live(version, zenodoRecord));
        }
    }
}
