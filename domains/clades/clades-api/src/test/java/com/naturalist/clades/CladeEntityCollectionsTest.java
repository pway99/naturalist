package com.naturalist.clades;

import com.naturalist.RandomValue;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeEntityCollections.InfoCollection;
import com.naturalist.clades.CladeEntityCollections.ReferenceCollection;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The placement checks read a clade's name and placement, so they judge it by those two alone. */
class CladeEntityCollectionsTest {

    private static final EolPageId ROSIDS = EolPageId.of("47107717");
    private static final EolPageId FABALES = EolPageId.of("4276");

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void forClade_noValidName_hasNoReferences_andIsCounted() {
        ReferenceCollection references = ReferenceCollection.empty();

        assertThat(references.forClade(CladeName.of("rosids"))).isEmpty();
        assertThat(counts.violations()).isEmpty();

        assertThat(references.forClade(null)).isEmpty();
        assertThat(references.forClade(CladeName.of("Not Kebab"))).isEmpty();
        assertThat(counts.violationsUnder("ReferenceCollection.forClade.clade")).hasSize(2);
    }

    @Test
    void aStoredCladeWithNoDescription_stillHoldsItsNode() {
        InfoCollection stored = InfoCollection.of(Set.of(clade("rosids", null, CladeInfo.OnEol.of(ROSIDS))));

        assertThat(stored.sharesBookmarkWith(clade("another", description(), CladeInfo.OnEol.of(ROSIDS)))).isTrue();
    }

    @Test
    void aStoredCladeWithNoDescription_stillHoldsItsPlaceBetweenRungs() {
        CladeInfo.BetweenRungs place = CladeInfo.BetweenRungs.of(ROSIDS, Set.of(FABALES));
        InfoCollection stored = InfoCollection.of(Set.of(clade("fabids", null, place)));

        assertThat(stored.duplicatesPlacementOf(clade("another", description(), place))).isTrue();
    }

    @Test
    void aCladeWithNoPlacement_isRefused() {
        assertThatThrownBy(() -> InfoCollection.empty().sharesBookmarkWith(clade("rosids", description(), null)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("sharesBookmarkWith.info.placement");
    }

    private static CladeInfo clade(String name, Description description, CladeInfo.Placement placement) {
        return new CladeInfo(CladeName.of(name), name, description, placement);
    }

    private static Description description() {
        return new Description(RandomValue.string(), RandomValue.string(), RandomValue.string(), RandomValue.string());
    }
}
