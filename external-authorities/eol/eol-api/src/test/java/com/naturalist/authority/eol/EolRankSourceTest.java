package com.naturalist.authority.eol;

import com.naturalist.authority.eol.EolRankEntityCollections.RankFactsCollection;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.hierarchy.EolTaxonName;
import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The forms an implementation inherits: each checks its own arguments, and asks the set form only for good ones. */
class EolRankSourceTest {

    private static final EolPageId LIFE = EolPageId.of("2913056");
    private static final EolPageId INSECTS = EolPageId.of("344");
    private static final EolPageId SPIDERS = EolPageId.of("1172");
    private static final EolLineage LINEAGE = new EolLineage(List.of(
            step("life", LIFE), step("unpaged", null), step("insecta", INSECTS)));

    private final List<Set<EolPageId>> asked = new ArrayList<>();
    private final EolRankSource source = pages -> {
        asked.add(pages);
        return RankFactsCollection.empty();
    };

    private static EolLineage.Step step(String name, EolPageId page) {
        return new EolLineage.Step(EolTaxonName.of(name), page, name, null, null);
    }

    @Test
    void factsFor_aLineage_asksForThePagesOnIt() {
        source.factsFor(LINEAGE, Set.of(INSECTS, SPIDERS));

        assertThat(asked).containsExactly(Set.of(INSECTS));
    }

    @Test
    void factsFor_aMissingLineageOrPages_isRefusedBeforeAnythingIsAsked() {
        assertThatThrownBy(() -> source.factsFor(null, Set.of(INSECTS))).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> source.factsFor(LINEAGE, null)).isInstanceOf(InvariantViolationException.class);
        assertThat(asked).isEmpty();
    }

    @Test
    void factsFor_aLineageWithoutSteps_isRefused() {
        assertThatThrownBy(() -> source.factsFor(new EolLineage(List.of()), Set.of(INSECTS)))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void factsFor_aMissingPage_isRefusedBeforeAnythingIsAsked() {
        assertThatThrownBy(() -> source.factsFor((EolPageId) null)).isInstanceOf(InvariantViolationException.class);
        assertThat(asked).isEmpty();
    }
}
