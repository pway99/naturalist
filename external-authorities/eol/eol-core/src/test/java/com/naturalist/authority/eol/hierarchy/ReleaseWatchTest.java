package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.hierarchy.EolReleaseStatus.Verdict;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class ReleaseWatchTest {

    private static final Instant FIRST = Instant.parse("2026-12-08T04:23:00Z");
    private static final Instant SECOND = Instant.parse("2026-12-09T04:23:00Z");

    private static final PublishedRelease V32 = PublishedRelease.of("18341714", "EOL Dynamic Hierarchy version 3.2",
            LocalDate.of(2026, 1, 22), "eolDH32a.zip", "e53a374ec9bfd8377923c4bbc4e92ac8", 200936409L);
    private static final PublishedRelease V33 = PublishedRelease.of("19000001", "EOL Dynamic Hierarchy version 3.3",
            LocalDate.of(2026, 11, 2), "eolDH33.zip", "0123456789abcdef0123456789abcdef", 210000000L);
    private static final PublishedRelease TEST_UPLOAD = PublishedRelease.of("13239663",
            "EOL Dynamic Hierarchy: DH223test.zip", LocalDate.of(2024, 8, 6), "13239663.dat",
            "01fc4cb450efb27888a1eeb0a39020bc", 3389L);

    private final MovableClock clock = new MovableClock(FIRST);
    private final StubReleases releases = new StubReleases();
    private final RecordingFeed feed = new RecordingFeed();
    private final ReleaseWatch watch = new ReleaseWatch(releases, feed, clock);

    private static EolHierarchyRelease live(String zenodoRecord, String version) {
        return new EolHierarchyRelease(EolReleaseName.forVersion(version), version, zenodoRecord,
                "e53a374ec9bfd8377923c4bbc4e92ac8", Instant.parse("2026-12-08T00:00:00Z"), 2551661L, 2164778L);
    }

    @Test
    void checkBeforeAnyImport_isNotImported_andAsksTheConceptRecord() {
        feed.answer = record -> V32;

        EolReleaseStatus status = watch.check();

        assertThat(feed.asked).containsExactly("13239662");
        assertThat(status.verdict()).isEqualTo(Verdict.NOT_IMPORTED);
        assertThat(status.live()).isNull();
        assertThat(status.published()).isEqualTo(V32);
        assertThat(status.checkedAt()).isEqualTo(FIRST);
        assertThat(status.lastSuccessAt()).isEqualTo(FIRST);
    }

    @Test
    void sameRecord_isCurrent() {
        releases.current = live("18341714", "3.2");
        feed.answer = record -> V32;

        EolReleaseStatus status = watch.check();

        assertThat(feed.asked).containsExactly("18341714");
        assertThat(status.verdict()).isEqualTo(Verdict.CURRENT);
        assertThat(status.live()).isEqualTo(releases.current);
    }

    @Test
    void sameVersionOtherRecord_isNewUpload() {
        releases.current = live("18341629", "3.2");
        feed.answer = record -> V32;

        assertThat(watch.check().verdict()).isEqualTo(Verdict.NEW_UPLOAD);
    }

    @Test
    void higherVersion_isNewerVersion() {
        releases.current = live("18341714", "3.2");
        feed.answer = record -> V33;

        EolReleaseStatus status = watch.check();

        assertThat(status.verdict()).isEqualTo(Verdict.NEWER_VERSION);
        assertThat(status.published()).isEqualTo(V33);
    }

    @Test
    void lowerVersion_isNewUpload() {
        releases.current = live("19000001", "3.3");
        feed.answer = record -> V32;

        assertThat(watch.check().verdict()).isEqualTo(Verdict.NEW_UPLOAD);
    }

    @Test
    void titleWithoutVersion_isUnknown() {
        releases.current = live("18341714", "3.2");
        feed.answer = record -> TEST_UPLOAD;

        EolReleaseStatus status = watch.check();

        assertThat(status.verdict()).isEqualTo(Verdict.UNKNOWN);
        assertThat(status.published()).isNull();
        assertThat(status.lastSuccessAt()).isNull();
        assertThat(status.live()).isEqualTo(releases.current);
    }

    @Test
    void titleWithoutVersionAfterSuccess_keepsLastPublishedAndLastSuccess() {
        releases.current = live("18341714", "3.2");
        feed.answer = record -> V32;
        watch.check();

        clock.now = SECOND;
        feed.answer = record -> TEST_UPLOAD;
        EolReleaseStatus status = watch.check();

        assertThat(status.verdict()).isEqualTo(Verdict.UNKNOWN);
        assertThat(status.published()).isEqualTo(V32);
        assertThat(status.lastSuccessAt()).isEqualTo(FIRST);
        assertThat(status.checkedAt()).isEqualTo(SECOND);
    }

    @Test
    void invalidStoredLiveRelease_isUnknown_notNotImported() {
        releases.current = new EolHierarchyRelease(EolReleaseName.forVersion("3.2"), "3.2", "not-a-record",
                "e53a374ec9bfd8377923c4bbc4e92ac8", Instant.parse("2026-12-08T00:00:00Z"), 2551661L, 2164778L);
        feed.answer = record -> V32;

        EolReleaseStatus status = watch.check();

        assertThat(status.verdict()).isEqualTo(Verdict.UNKNOWN);
        assertThat(status.live()).isNull();
        assertThat(status.published()).isNull();
        assertThat(feed.asked).isEmpty();
    }

    @Test
    void failureAfterSuccess_keepsLastPublishedAndLastSuccess() {
        releases.current = live("18341714", "3.2");
        feed.answer = record -> V32;
        watch.check();

        clock.now = SECOND;
        feed.answer = record -> {
            throw new IllegalStateException("Zenodo answered 503");
        };
        EolReleaseStatus status = watch.check();

        assertThat(status.verdict()).isEqualTo(Verdict.UNKNOWN);
        assertThat(status.published()).isEqualTo(V32);
        assertThat(status.lastSuccessAt()).isEqualTo(FIRST);
        assertThat(status.checkedAt()).isEqualTo(SECOND);
        assertThat(status.live()).isEqualTo(releases.current);
        assertThat(watch.status()).isEqualTo(status);
    }

    @Test
    void failureBeforeAnySuccess_isUnknown_withNothingPublished() {
        feed.answer = record -> {
            throw new IllegalStateException("Zenodo answered 500");
        };

        EolReleaseStatus status = watch.check();

        assertThat(status.verdict()).isEqualTo(Verdict.UNKNOWN);
        assertThat(status.published()).isNull();
        assertThat(status.lastSuccessAt()).isNull();
    }

    @Test
    void liveReadFailure_isUnknown_andDoesNotAskTheFeed() {
        feed.answer = record -> V32;
        releases.failure = new IllegalStateException("database unavailable");

        EolReleaseStatus status = watch.check();

        assertThat(status.verdict()).isEqualTo(Verdict.UNKNOWN);
        assertThat(feed.asked).isEmpty();
    }

    @Test
    void invalidAnswer_isUnknown_andKeepsTheLastGoodOne() {
        releases.current = live("18341714", "3.2");
        feed.answer = record -> V32;
        watch.check();

        clock.now = SECOND;
        feed.answer = record -> PublishedRelease.of("19000001", "EOL Dynamic Hierarchy version 3.3",
                LocalDate.of(2026, 11, 2), null, null, null);
        EolReleaseStatus status = watch.check();

        assertThat(status.verdict()).isEqualTo(Verdict.UNKNOWN);
        assertThat(status.published()).isEqualTo(V32);
        assertThat(status.lastSuccessAt()).isEqualTo(FIRST);
    }

    @Test
    void liveVersionThatIsNotANumber_isAnInvalidLiveRelease_andUnknown() {
        releases.current = new EolHierarchyRelease(EolReleaseName.of("dh-3-2a"), "3.2a", "18341714",
                "e53a374ec9bfd8377923c4bbc4e92ac8", Instant.parse("2026-12-08T00:00:00Z"), 2551661L, 2164778L);
        feed.answer = record -> V32;

        EolReleaseStatus status = watch.check();

        assertThat(status.verdict()).isEqualTo(Verdict.UNKNOWN);
        assertThat(status.live()).isNull();
        assertThat(feed.asked).isEmpty();
    }

    @Test
    void status_beforeFirstCheck_isNotYetChecked() {
        EolReleaseStatus status = watch.status();

        assertThat(status.verdict()).isEqualTo(Verdict.UNKNOWN);
        assertThat(status.live()).isNull();
        assertThat(status.published()).isNull();
        assertThat(status.lastSuccessAt()).isNull();
        assertThat(status.checkedAt()).isEqualTo(FIRST);
    }

    @Test
    void status_neverCallsTheFeed() {
        feed.answer = record -> V32;

        watch.status();
        watch.status();
        assertThat(feed.asked).isEmpty();

        EolReleaseStatus checked = watch.check();
        assertThat(watch.status()).isEqualTo(checked);
        assertThat(feed.asked).hasSize(1);
    }

    private static final class RecordingFeed implements EolHierarchyPublications {
        private final List<String> asked = new ArrayList<>();
        private Function<String, PublishedRelease> answer;

        @Override
        public PublishedRelease latest(String zenodoRecord) {
            asked.add(zenodoRecord);
            return answer.apply(zenodoRecord);
        }
    }

    private static final class StubReleases implements EolHierarchyRepository.ReleaseRepository {
        private EolHierarchyRelease current;
        private RuntimeException failure;

        @Override
        public Optional<EolHierarchyRelease> getCurrent() {
            if (failure != null) {
                throw failure;
            }
            return Optional.ofNullable(current);
        }

        @Override
        public Optional<EolHierarchyRelease> getByName(EolReleaseName name) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<EolHierarchyRelease> getByEntityNameSet(Set<EolReleaseName> nameSet) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Page<EolHierarchyRelease> getPage(PageRequest pageRequest) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void insert(EolHierarchyRelease entity) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void update(EolHierarchyRelease entity) {
            throw new UnsupportedOperationException();
        }

        @Override
        public EolHierarchyRelease save(EolHierarchyRelease entity) {
            throw new UnsupportedOperationException();
        }
    }

    private static final class MovableClock extends Clock {
        private Instant now;

        MovableClock(Instant now) {
            this.now = now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
