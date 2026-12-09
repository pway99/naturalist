package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EolTaxonTest {

    private static final Observer observer = Observer.forClass(EolTaxonTest.class);
    private static final EolProvenance PROVENANCE = new EolProvenance("dh-3-2", "EOL", null);

    private static EolTaxon taxon(String canonicalName) {
        return new EolTaxon(EolTaxonName.fromTaxonId("EOL-000000000001"), null, "Life", canonicalName,
                null, null, EolPageId.of("1"), EolLandmark.of(3), PROVENANCE);
    }

    @Test
    void lifeShapedTaxonWithoutParentOrRankIsValid() {
        InvariantObservation result = observer.forMethod("lifeShapedTaxonWithoutParentOrRankIsValid")
                .namedEntity(taxon("Life"), "taxon");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void blankCanonicalNameIsAViolation() {
        InvariantObservation result = observer.forMethod("blankCanonicalNameIsAViolation")
                .namedEntity(taxon(" "), "taxon");

        assertThat(result.violations()).anyMatch(v -> v.name().contains("canonicalName"));
    }

    @Test
    void synonymMatchWithoutSynonymIsAViolation() {
        EolNameMatch match = new EolNameMatch(taxon("Life"), EolNameMatch.Via.SYNONYM, null);

        InvariantObservation result = observer.forMethod("synonymMatchWithoutSynonymIsAViolation")
                .observable(match, "match");

        assertThat(result.violations()).isNotEmpty();
    }

    @Test
    void acceptedNameMatchWithoutSynonymIsValid() {
        EolNameMatch match = new EolNameMatch(taxon("Life"), EolNameMatch.Via.ACCEPTED_NAME, null);

        InvariantObservation result = observer.forMethod("acceptedNameMatchWithoutSynonymIsValid")
                .observable(match, "match");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void emptyLineageIsAViolation() {
        InvariantObservation result = observer.forMethod("emptyLineageIsAViolation")
                .observable(EolLineage.of(List.of()), "lineage");

        assertThat(result.violations()).isNotEmpty();
    }

    @Test
    void lineageCarriesOneStepPerTaxon() {
        EolLineage lineage = EolLineage.of(List.of(taxon("Life")));

        assertThat(lineage.steps()).hasSize(1);
        assertThat(lineage.steps().get(0).canonicalName()).isEqualTo("Life");
    }
}
