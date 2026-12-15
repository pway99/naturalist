package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

    private static Set<String> findingViolations(EolFinding.Kind kind, EolTaxonName resolved) {
        EolFinding finding = new EolFinding(EolRank.of("genus"), "Apis", kind, resolved);
        return observer.forMethod("findingViolations").observable(finding, "finding").violationNames();
    }

    @Test
    void finding_acceptedOrSynonym_withoutResolved_isInvalid() {
        assertThat(findingViolations(EolFinding.Kind.ACCEPTED, null)).anyMatch(name -> name.contains("resolvedWhenFound"));
        assertThat(findingViolations(EolFinding.Kind.SYNONYM, null)).anyMatch(name -> name.contains("resolvedWhenFound"));
        assertThat(findingViolations(EolFinding.Kind.ACCEPTED, EolTaxonName.fromTaxonId("EOL-000000000003"))).isEmpty();
    }

    @Test
    void finding_unknownOrAmbiguous_withResolved_isInvalid() {
        EolTaxonName apis = EolTaxonName.fromTaxonId("EOL-000000000003");

        assertThat(findingViolations(EolFinding.Kind.UNKNOWN, apis)).anyMatch(name -> name.contains("unresolvedWhenNotFound"));
        assertThat(findingViolations(EolFinding.Kind.AMBIGUOUS, apis)).anyMatch(name -> name.contains("unresolvedWhenNotFound"));
        assertThat(findingViolations(EolFinding.Kind.UNKNOWN, null)).isEmpty();
    }

    @Test
    void finding_disagrees_mayCarryEither() {
        assertThat(findingViolations(EolFinding.Kind.DISAGREES, null)).isEmpty();
        assertThat(findingViolations(EolFinding.Kind.DISAGREES, EolTaxonName.fromTaxonId("EOL-000000000003"))).isEmpty();
    }

    @Test
    void placement_lineageEndingElsewhere_isInvalid() {
        EolTaxon insecta = taxon("EOL-000000000002", "Insecta");
        EolTaxon apis = taxon("EOL-000000000003", "Apis");
        EolPlacement placement = new EolPlacement(apis, EolLineage.of(List.of(apis, insecta)), List.of(),
                EolReleaseName.of("dh-3-2"));

        InvariantObservation result = observer.forMethod("placement_lineageEndingElsewhere_isInvalid")
                .observable(placement, "placement");

        assertThat(result.violationNames()).anyMatch(name -> name.contains("lineageEndsAtPlaced"));
    }

    @Test
    void lineageContains_blank_isRefused() {
        EolTaxon apis = taxon("EOL-000000000003", "Apis");
        EolPlacement placement = new EolPlacement(apis, EolLineage.of(List.of(apis)), List.of(),
                EolReleaseName.of("dh-3-2"));

        assertThatThrownBy(() -> placement.lineageContains(" "))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("canonicalName");
    }

    /** Records allow a lineage with a null step past its invariants; lineageContains refuses rather than guess. */
    @Test
    void lineageContains_nullStep_isRefused() {
        EolTaxon apis = taxon("EOL-000000000003", "Apis");
        List<EolLineage.Step> steps = new ArrayList<>();
        steps.add(null);
        EolPlacement placement = new EolPlacement(apis, new EolLineage(steps), List.of(),
                EolReleaseName.of("dh-3-2"));

        assertThatThrownBy(() -> placement.lineageContains("Apis"))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("lineageSteps");
    }
}
