package com.naturalist.vertebrates;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.EntityName;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.insects.InsectRankName;
import com.naturalist.taxonomy.LinealRank;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VertebrateJournalSectionTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static VertebrateJournalSection sectionFor(EntityRef subject) {
        return new VertebrateJournalSection(null, List.of(), "/vertebrates/families/corvidae", subject);
    }

    @Test
    void shareSubjectEncodesThisRank() {
        EntityRef subject = new EntityRef(new VertebratesDomain(), (EntityName) VertebrateRankName.of("corvidae", LinealRank.FAMILY));

        assertThat(sectionFor(subject).shareSubject()).isEqualTo("vertebrates|FAMILY|corvidae");
        assertThat(counts.violations()).isEmpty();
    }

    @Test
    void shareSubjectRefusesAnotherDomainsRank() {
        EntityRef subject = new EntityRef(new VertebratesDomain(), (EntityName) InsectRankName.of("apidae", LinealRank.FAMILY));

        assertThatThrownBy(() -> sectionFor(subject).shareSubject())
                .isInstanceOf(InvariantViolationException.class);
        assertThat(counts.violations("VertebrateJournalSection.shareSubject.subjectIsVertebrateRank")).hasSize(1);
    }

    @Test
    void shareSubjectRefusesAMissingSubject() {
        assertThatThrownBy(() -> sectionFor(null).shareSubject())
                .isInstanceOf(InvariantViolationException.class);
        assertThat(counts.violations("VertebrateJournalSection.shareSubject.subject")).hasSize(1);
        assertThat(counts.violations("VertebrateJournalSection.shareSubject.subjectIsVertebrateRank")).hasSize(1);
    }
}
