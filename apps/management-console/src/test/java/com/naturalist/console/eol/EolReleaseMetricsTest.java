package com.naturalist.console.eol;

import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery.ReleaseStatusQuery;
import com.naturalist.authority.eol.hierarchy.EolHierarchyRelease;
import com.naturalist.authority.eol.hierarchy.EolReleaseName;
import com.naturalist.authority.eol.hierarchy.EolReleaseStatus;
import com.naturalist.authority.eol.hierarchy.EolReleaseStatus.Verdict;
import com.naturalist.authority.eol.hierarchy.PublishedRelease;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The release watch's gauge values, read off a scripted status. The gauges register on the global registry,
 * which keeps the first supplier per name, so the values are read from the methods the suppliers call.
 */
class EolReleaseMetricsTest {

    private static final Instant CHECKED = Instant.parse("2026-12-09T04:23:00Z");
    private static final PublishedRelease V33 = PublishedRelease.of("19000001", "EOL Dynamic Hierarchy version 3.3",
            LocalDate.of(2026, 11, 2), "eolDH33.zip", "0123456789abcdef0123456789abcdef", 210000000L);

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private final AtomicReference<EolReleaseStatus> status =
            new AtomicReference<>(EolReleaseStatus.notYetChecked(CHECKED));
    private final ReleaseStatusQuery query = status::get;

    private static EolHierarchyRelease live(String zenodoRecord, String version) {
        return new EolHierarchyRelease(EolReleaseName.forVersion(version), version, zenodoRecord,
                "e53a374ec9bfd8377923c4bbc4e92ac8", Instant.parse("2026-12-08T00:00:00Z"), 2551661L, 2164778L);
    }

    @Test
    void newerVersion_setsNewerGauge() {
        EolReleaseMetrics metrics = new EolReleaseMetrics(query);
        status.set(new EolReleaseStatus(live("18341714", "3.2"), V33, Verdict.NEWER_VERSION, CHECKED, CHECKED));

        assertThat(metrics.newer()).isEqualTo(1.0);
        assertThat(metrics.upload()).isEqualTo(0.0);
    }

    @Test
    void newUpload_setsUploadGauge() {
        EolReleaseMetrics metrics = new EolReleaseMetrics(query);
        status.set(new EolReleaseStatus(live("18341629", "3.3"), V33, Verdict.NEW_UPLOAD, CHECKED, CHECKED));

        assertThat(metrics.upload()).isEqualTo(1.0);
        assertThat(metrics.newer()).isEqualTo(0.0);
    }

    @Test
    void current_setsNeitherGauge() {
        EolReleaseMetrics metrics = new EolReleaseMetrics(query);
        status.set(new EolReleaseStatus(live("19000001", "3.3"), V33, Verdict.CURRENT, CHECKED, CHECKED));

        assertThat(metrics.newer()).isEqualTo(0.0);
        assertThat(metrics.upload()).isEqualTo(0.0);
    }

    @Test
    void beforeAnyCheck_lastSuccessIsNaN() {
        assertThat(new EolReleaseMetrics(query).lastSuccess()).isNaN();
    }

    @Test
    void afterASuccess_lastSuccessIsEpochSeconds() {
        EolReleaseMetrics metrics = new EolReleaseMetrics(query);
        status.set(new EolReleaseStatus(live("19000001", "3.3"), V33, Verdict.CURRENT, CHECKED, CHECKED));

        assertThat(metrics.lastSuccess()).isEqualTo((double) CHECKED.getEpochSecond());
    }

    @Test
    void beforeAnImport_theLiveSeriesIsTaggedNone() {
        EolReleaseMetrics metrics = new EolReleaseMetrics(query);

        assertThat(metrics.liveSeries()).containsExactly("none/none");
        assertThat(metrics.live("none", "none")).isEqualTo(1.0);
    }

    @Test
    void liveRelease_registersItsSeries_andRetiresTheNoneOne() {
        EolReleaseMetrics metrics = new EolReleaseMetrics(query);
        status.set(new EolReleaseStatus(live("19000001", "3.3"), V33, Verdict.CURRENT, CHECKED, CHECKED));

        metrics.newer();

        assertThat(metrics.liveSeries()).containsExactlyInAnyOrder("none/none", "3.3/19000001");
        assertThat(metrics.live("3.3", "19000001")).isEqualTo(1.0);
        assertThat(metrics.live("none", "none")).isEqualTo(0.0);
    }

    @Test
    void promotion_movesTheLiveSeriesToTheNewRelease() {
        EolReleaseMetrics metrics = new EolReleaseMetrics(query);
        status.set(new EolReleaseStatus(live("18341714", "3.2"), V33, Verdict.NEWER_VERSION, CHECKED, CHECKED));
        metrics.newer();
        status.set(new EolReleaseStatus(live("19000001", "3.3"), V33, Verdict.CURRENT, CHECKED, CHECKED));
        metrics.newer();

        assertThat(metrics.live("3.2", "18341714")).isEqualTo(0.0);
        assertThat(metrics.live("3.3", "19000001")).isEqualTo(1.0);
    }

    @Test
    void invalidStatus_gaugesAnswerNaN_registerNoLiveSeries_andIsObserved() {
        EolReleaseMetrics metrics = new EolReleaseMetrics(query);
        status.set(new EolReleaseStatus(live("19000001", "3.3"), null, Verdict.CURRENT, CHECKED, null));

        assertThat(metrics.newer()).isNaN();
        assertThat(metrics.upload()).isNaN();
        assertThat(metrics.lastSuccess()).isNaN();
        assertThat(metrics.liveSeries()).containsExactly("none/none");
        assertThat(counts.violationsUnder("EolReleaseMetrics.newer")).isNotEmpty();
    }

    @Test
    void liveWithANullArgument_answersNaN_andIsObserved() {
        EolReleaseMetrics metrics = new EolReleaseMetrics(query);

        assertThat(metrics.live(null, "19000001")).isNaN();
        assertThat(metrics.live("3.3", null)).isNaN();
        assertThat(counts.violationsUnder("EolReleaseMetrics.live")).hasSize(2);
    }
}
