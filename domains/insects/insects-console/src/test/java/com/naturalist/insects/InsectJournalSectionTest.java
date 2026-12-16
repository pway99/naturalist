package com.naturalist.insects;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.EntityName;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.plants.PlantRankName;
import com.naturalist.taxonomy.LinealRank;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InsectJournalSectionTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static InsectJournalSection sectionFor(EntityRef subject) {
        return new InsectJournalSection(null, List.of(), "/insects/family/apidae", subject);
    }

    @Test
    void shareSubjectEncodesThisRank() {
        EntityRef subject = new EntityRef(new InsectsDomain(), (EntityName) InsectRankName.of("apidae", LinealRank.FAMILY));

        assertThat(sectionFor(subject).shareSubject()).isEqualTo("insects|FAMILY|apidae");
        assertThat(counts.violations()).isEmpty();
    }

    @Test
    void shareSubjectRefusesAnotherDomainsRank() {
        EntityRef subject = new EntityRef(new InsectsDomain(), (EntityName) PlantRankName.of("lamiaceae", LinealRank.FAMILY));

        assertThatThrownBy(() -> sectionFor(subject).shareSubject())
                .isInstanceOf(InvariantViolationException.class);
        assertThat(counts.violations("InsectJournalSection.shareSubject.subjectIsInsectRank")).hasSize(1);
    }

    @Test
    void shareSubjectRefusesAMissingSubject() {
        assertThatThrownBy(() -> sectionFor(null).shareSubject())
                .isInstanceOf(InvariantViolationException.class);
        assertThat(counts.violations("InsectJournalSection.shareSubject.subject")).hasSize(1);
        assertThat(counts.violations("InsectJournalSection.shareSubject.subjectIsInsectRank")).hasSize(1);
    }
}
