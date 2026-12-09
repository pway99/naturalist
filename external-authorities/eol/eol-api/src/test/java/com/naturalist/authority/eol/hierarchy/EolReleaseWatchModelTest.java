package com.naturalist.authority.eol.hierarchy;

import com.naturalist.observability.Observer;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class EolReleaseWatchModelTest {

    private static final Observer observer = Observer.forClass(EolReleaseWatchModelTest.class);

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void notYetChecked_withNoInstant_doesNotThrow() {
        EolReleaseStatus status = EolReleaseStatus.notYetChecked(null);

        assertThat(status.verdict()).isEqualTo(EolReleaseStatus.Verdict.UNKNOWN);
        assertThat(observer.forMethod("notYetChecked_withNoInstant_doesNotThrow").observable(status, "status")
                .violations()).isNotEmpty();
    }

    @Test
    void publishedReleaseInvariants_withNoTitle_countNothingUnderParse() {
        PublishedRelease release = new PublishedRelease("18341714", null, null, LocalDate.of(2026, 1, 22),
                "eolDH32a.zip", "e53a374ec9bfd8377923c4bbc4e92ac8", 200936409L);

        assertThat(observer.forMethod("publishedReleaseInvariants_withNoTitle_countNothingUnderParse")
                .observable(release, "release").violations()).isNotEmpty();
        assertThat(counts.violations("DhVersions.parse.title")).isEmpty();
    }

    @Test
    void of_withNoTitle_countsNothing() {
        PublishedRelease release = PublishedRelease.of("18341714", null, LocalDate.of(2026, 1, 22),
                "eolDH32a.zip", "e53a374ec9bfd8377923c4bbc4e92ac8", 200936409L);

        assertThat(release.version()).isNull();
        assertThat(counts.violations()).isEmpty();
    }
}
