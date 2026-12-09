package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.hierarchy.EolReleaseStatus.Verdict;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.Metric;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * The release watch: compares the live release with the newest one {@link EolHierarchyPublications} answers, and
 * keeps the last answer for {@link #status()}, which never asks the feed.
 *
 * <p>A check degrades and never throws (the metrics-page ruling): a failed read of the live release, an invalid
 * stored live release (its {@code invariants()} include a dotted-number version), a failed or invalid answer
 * from the feed, and another record whose title names no version are each observed and answer {@code UNKNOWN}, keeping the last good
 * {@code published} and {@code lastSuccessAt}; all of them count as {@code failed}. Each check counts {@value #CHECK_METER}, tagged {@code outcome} {@code ok} or
 * {@code failed}.
 */
@DomainService
class ReleaseWatch implements EolReleaseCheckCommand, EolHierarchyQuery.ReleaseStatusQuery {

    static final String CHECK_METER = "eol.hierarchy.release.check";

    private static final Observer observer = Observer.forClass(ReleaseWatch.class);

    private final EolHierarchyRepository.ReleaseRepository releases;
    private final EolHierarchyPublications publications;
    private final Clock clock;

    private volatile @Nullable EolReleaseStatus last;

    ReleaseWatch(EolHierarchyRepository.ReleaseRepository releases, EolHierarchyPublications publications, Clock clock) {
        this.releases = Objects.requireNonNull(releases, "releases");
        this.publications = Objects.requireNonNull(publications, "publications");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public EolReleaseStatus status() {
        EolReleaseStatus status = last;
        return status != null ? status : EolReleaseStatus.notYetChecked(clock.instant());
    }

    @Override
    public EolReleaseStatus check() {
        MethodObserver methodObserver = observer.forMethod("check");
        Instant now = clock.instant();
        Optional<EolHierarchyRelease> current;
        try {
            current = releases.getCurrent();
        } catch (RuntimeException e) {
            methodObserver.noticeError("getCurrent", e, Handling.SWALLOWED);
            return failed(now, previous().live());
        }
        Optional<EolHierarchyRelease> stored = current;
        if (stored.isPresent()
                && methodObserver.state(i -> i.namedEntity(stored.get(), "live")).observe(Level.WARN).isNotValid()) {
            return failed(now, null);
        }
        EolHierarchyRelease live = stored.orElse(null);
        PublishedRelease published;
        try {
            published = publications.latest(live == null ? EolHierarchyPublications.CONCEPT_RECORD : live.zenodoRecord());
        } catch (RuntimeException e) {
            methodObserver.noticeError("latest", e, Handling.SWALLOWED);
            return failed(now, live);
        }
        if (methodObserver.state(i -> i.valueObject(published, "published")).observe(Level.WARN).isNotValid()) {
            return failed(now, live);
        }
        boolean otherRecord = live != null && !live.zenodoRecord().equals(published.zenodoRecord());
        if (otherRecord && methodObserver.state(i -> i.notNull(published.version(), "publishedVersion"))
                .observe(Level.WARN)
                .isNotValid()) {
            return failed(now, live);
        }
        return keep(new EolReleaseStatus(live, published, verdictOf(live, published), now, now), "ok");
    }

    /** The verdict on two releases {@link #check} has found comparable. */
    private static Verdict verdictOf(@Nullable EolHierarchyRelease live, PublishedRelease published) {
        if (live == null) {
            return Verdict.NOT_IMPORTED;
        }
        if (live.zenodoRecord().equals(published.zenodoRecord())) {
            return Verdict.CURRENT;
        }
        return DhVersions.compare(published.version(), live.version()) > 0 ? Verdict.NEWER_VERSION : Verdict.NEW_UPLOAD;
    }

    private EolReleaseStatus failed(Instant now, @Nullable EolHierarchyRelease live) {
        EolReleaseStatus previous = previous();
        return keep(new EolReleaseStatus(live, previous.published(), Verdict.UNKNOWN, now, previous.lastSuccessAt()),
                "failed");
    }

    private EolReleaseStatus previous() {
        EolReleaseStatus status = last;
        return status != null ? status : EolReleaseStatus.notYetChecked(clock.instant());
    }

    private EolReleaseStatus keep(EolReleaseStatus status, String outcome) {
        last = status;
        Metric.counter(CHECK_METER).tag("outcome", outcome).incrementCounter();
        return status;
    }
}
