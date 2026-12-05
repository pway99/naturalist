package com.naturalist.clades;

import com.naturalist.test.observability.ObserverCount;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link Clade#find} observes the name it was given at WARN and still answers: a null or malformed name is counted
 * and answers empty, a well-formed one is not counted whether or not a clade holds it.
 */
class CladeFindTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void findByName_malformed_isEmptyAndCountedAtWarn() {
        assertThat(Clade.find(CladeName.of("Holometabola"))).isEmpty();

        assertThat(counts.violationsUnder("Clade.find.name")).hasSize(1);
        assertThat(counts.violations("Clade.find.name"))
                .singleElement()
                .extracting(ObserverCount::level)
                .isEqualTo("warn");
    }

    @Test
    void findByName_null_isEmptyAndCounted() {
        assertThat(Clade.find((CladeName) null)).isEmpty();
        assertThat(Clade.find(CladeName.of(null))).isEmpty();

        assertThat(counts.violationsUnder("Clade.find.name")).hasSize(2);
    }

    @Test
    void findByName_wellFormed_isNotCounted() {
        assertThat(Clade.find(CladeName.of("holometabola"))).contains(new Holometabola());
        assertThat(Clade.find(CladeName.of("not-a-real-clade"))).isEmpty();

        assertThat(counts.violationsUnder("Clade.find")).isEmpty();
    }

    @Test
    void findBySlug_malformed_isEmptyAndCountedAtWarn() {
        assertThat(Clade.find("Not_A_Slug")).isEmpty();

        assertThat(counts.violationsUnder("Clade.find.slug")).hasSize(1);
        assertThat(counts.violations("Clade.find.slug"))
                .singleElement()
                .extracting(ObserverCount::level)
                .isEqualTo("warn");
    }

    @Test
    void findBySlug_nullOrBlank_isEmptyAndCounted() {
        assertThat(Clade.find((String) null)).isEmpty();
        assertThat(Clade.find(" ")).isEmpty();

        assertThat(counts.violationsUnder("Clade.find.slug")).hasSize(2);
    }

    @Test
    void findBySlug_wellFormed_isNotCounted() {
        assertThat(Clade.find("papilionidae")).contains(new Papilionidae());
        assertThat(Clade.find("not-a-real-clade")).isEmpty();

        assertThat(counts.violationsUnder("Clade.find")).isEmpty();
    }

    @Test
    void of_countsOnlyItsOwnLookup() {
        assertThat(Clade.of(null)).isNull();

        assertThat(counts.violationsUnder("Clade.of.clade")).hasSize(1);
        assertThat(counts.violationsUnder("Clade.find")).isEmpty();
    }
}
