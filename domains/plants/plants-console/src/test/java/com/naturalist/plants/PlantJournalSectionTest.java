package com.naturalist.plants;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.EntityName;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.arachnids.ArachnidRankName;
import com.naturalist.taxonomy.LinealRank;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PlantJournalSectionTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static PlantJournalSection sectionFor(EntityRef subject) {
        return new PlantJournalSection(null, List.of(), "/plants/family/lamiaceae", subject);
    }

    @Test
    void shareSubjectEncodesThisRank() {
        EntityRef subject = new EntityRef(new PlantsDomain(), (EntityName) PlantRankName.of("lamiaceae", LinealRank.FAMILY));

        assertThat(sectionFor(subject).shareSubject()).isEqualTo("plants|FAMILY|lamiaceae");
        assertThat(counts.violations()).isEmpty();
    }

    @Test
    void shareSubjectRefusesAnotherDomainsRank() {
        EntityRef subject = new EntityRef(new PlantsDomain(), (EntityName) ArachnidRankName.of("araneidae", LinealRank.FAMILY));

        assertThatThrownBy(() -> sectionFor(subject).shareSubject())
                .isInstanceOf(InvariantViolationException.class);
        assertThat(counts.violations("PlantJournalSection.shareSubject.subjectIsPlantRank")).hasSize(1);
    }

    @Test
    void shareSubjectRefusesAMissingSubject() {
        assertThatThrownBy(() -> sectionFor(null).shareSubject())
                .isInstanceOf(InvariantViolationException.class);
        assertThat(counts.violations("PlantJournalSection.shareSubject.subject")).hasSize(1);
        assertThat(counts.violations("PlantJournalSection.shareSubject.subjectIsPlantRank")).hasSize(1);
    }
}
