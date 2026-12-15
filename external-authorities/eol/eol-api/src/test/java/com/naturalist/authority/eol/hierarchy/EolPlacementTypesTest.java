package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EolPlacementTypesTest {

    private static final Observer observer = Observer.forClass(EolPlacementTypesTest.class);
    private static final EolProvenance PROVENANCE = new EolProvenance("dh-3-2", "EOL", null);

    private static EolTaxon taxon(String id, String canonicalName) {
        return new EolTaxon(EolTaxonName.fromTaxonId(id), null, canonicalName, canonicalName,
                null, null, EolPageId.of("1"), null, PROVENANCE);
    }

    @Test
    void proposedLineage_allBlank_isInvalid() {
        EolProposedLineage lineage = new EolProposedLineage(null, " ", null, "", null, null);

        InvariantObservation result = observer.forMethod("proposedLineage_allBlank_isInvalid")
                .observable(lineage, "lineage");

        assertThat(result.violations()).isNotEmpty();
    }

    @Test
    void deepestFirst_speciesThenGenus_skipsNulls() {
        EolProposedLineage lineage = new EolProposedLineage("Animalia", null, null, null, "Apis", "Apis mellifera");

        List<Map.Entry<EolRank, String>> deepest = lineage.deepestFirst();

        assertThat(deepest).containsExactly(
                Map.entry(EolRank.of("species"), "Apis mellifera"),
                Map.entry(EolRank.of("genus"), "Apis"),
                Map.entry(EolRank.of("kingdom"), "Animalia"));
    }

    @Test
    void placement_placedWithoutLineage_isInvalid() {
        EolPlacement placement = new EolPlacement(taxon("EOL-000000000001", "Apis"), null, List.of(),
                EolReleaseName.of("dh-3-2"));

        InvariantObservation result = observer.forMethod("placement_placedWithoutLineage_isInvalid")
                .observable(placement, "placement");

        assertThat(result.violations()).isNotEmpty();
    }

    @Test
    void lineageContains_insecta_onApisLineage_true() {
        EolTaxon insecta = taxon("EOL-000000000002", "Insecta");
        EolTaxon apis = taxon("EOL-000000000003", "Apis");
        EolPlacement placement = new EolPlacement(apis, EolLineage.of(List.of(insecta, apis)), List.of(),
                EolReleaseName.of("dh-3-2"));

        assertThat(placement.isPlaced()).isTrue();
        assertThat(placement.lineageContains("Insecta")).isTrue();
        assertThat(placement.lineageContains("insecta")).isFalse();
        assertThat(placement.lineageContains("Araneae")).isFalse();
    }
}
