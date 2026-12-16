package com.naturalist.arachnids;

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

class ArachnidJournalSectionTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static ArachnidJournalSection sectionFor(EntityRef subject) {
        return new ArachnidJournalSection(null, List.of(), "/arachnids/family/araneidae", subject);
    }

    @Test
    void shareSubjectEncodesThisRank() {
        EntityRef subject = new EntityRef(new ArachnidsDomain(), (EntityName) ArachnidRankName.of("araneidae", LinealRank.FAMILY));

        assertThat(sectionFor(subject).shareSubject()).isEqualTo("arachnids|FAMILY|araneidae");
        assertThat(counts.violations()).isEmpty();
    }

    @Test
    void shareSubjectRefusesAnotherDomainsRank() {
        EntityRef subject = new EntityRef(new ArachnidsDomain(), (EntityName) InsectRankName.of("apidae", LinealRank.FAMILY));

        assertThatThrownBy(() -> sectionFor(subject).shareSubject())
                .isInstanceOf(InvariantViolationException.class);
        assertThat(counts.violations("ArachnidJournalSection.shareSubject.subjectIsArachnidRank")).hasSize(1);
    }

    @Test
    void shareSubjectRefusesAMissingSubject() {
        assertThatThrownBy(() -> sectionFor(null).shareSubject())
                .isInstanceOf(InvariantViolationException.class);
        assertThat(counts.violations("ArachnidJournalSection.shareSubject.subject")).hasSize(1);
        assertThat(counts.violations("ArachnidJournalSection.shareSubject.subjectIsArachnidRank")).hasSize(1);
    }
}
