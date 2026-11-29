package com.naturalist.soil.observation;

import com.naturalist.ddd.NamedValues;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class NutrientsTest {

    @Test
    void everyCataloguedNutrientDeclaresItsChemistry() {
        // Drift guard: a nutrient added to ALL without a chemistry entry silently
        // renders as an unlinked row, which no other test would notice.
        for (NutrientName name : Nutrients.ALL) {
            assertThat(Nutrients.chemistryOf(name))
                    .as("nutrient '%s' must declare the substance it measures", NamedValues.value(name))
                    .isPresent();
        }
    }

    @Test
    void bothCalciumFractionsReferenceTheSameElement() {
        // The exchangeable/soluble split is how the lab extracts, not two substances.
        assertThat(Nutrients.chemistryOf(Nutrients.CALCIUM_EXCHANGEABLE).orElseThrow().substance())
                .isEqualTo(Nutrients.chemistryOf(Nutrients.CALCIUM_SOLUBLE).orElseThrow().substance());
    }

    @Test
    void oxideEquivalentsAreMarkedAsSuch() {
        assertThat(Nutrients.chemistryOf(Nutrients.PHOSPHORUS_P2O5).orElseThrow())
                .satisfies(c -> {
                    assertThat(NamedValues.value(c.substance())).isEqualTo("phosphorus");
                    assertThat(c.reportedForm()).isEqualTo(ReportedForm.OXIDE_EQUIVALENT);
                });
        assertThat(Nutrients.chemistryOf(Nutrients.POTASSIUM_EXCHANGEABLE).orElseThrow().reportedForm())
                .isEqualTo(ReportedForm.OXIDE_EQUIVALENT);
    }

    @Test
    void ionsAreMarkedAsIons() {
        assertThat(Nutrients.chemistryOf(Nutrients.SULFATE).orElseThrow())
                .satisfies(c -> {
                    assertThat(NamedValues.value(c.substance())).isEqualTo("sulfur");
                    assertThat(c.reportedForm()).isEqualTo(ReportedForm.ION);
                });
        assertThat(Nutrients.chemistryOf(Nutrients.CHLORIDE).orElseThrow())
                .satisfies(c -> {
                    assertThat(NamedValues.value(c.substance())).isEqualTo("chlorine");
                    assertThat(c.reportedForm()).isEqualTo(ReportedForm.ION);
                });
        assertThat(NamedValues.value(Nutrients.chemistryOf(Nutrients.NITRATE_N).orElseThrow().substance()))
                .isEqualTo("nitrogen");
    }

    @Test
    void nitrateNitrogenIsReportedOnTheElementsBasisNotTheIons() {
        // FGL prints this row "Nitrate-Nitrogen" (NO3-N): the number is a nitrogen mass,
        // not a nitrate mass (NO3 62 g/mol vs N 14 g/mol). Locks in the fix for the
        // tooltip misstating the basis by 4.43x -- do not flip this back to ION.
        assertThat(Nutrients.chemistryOf(Nutrients.NITRATE_N).orElseThrow().reportedForm())
                .isEqualTo(ReportedForm.ELEMENTAL);
    }

    @Test
    void micronutrientsReferenceTheirOwnElement() {
        assertThat(NamedValues.value(Nutrients.chemistryOf(Nutrients.BORON).orElseThrow().substance()))
                .isEqualTo("boron");
        assertThat(Nutrients.chemistryOf(Nutrients.ZINC).orElseThrow().reportedForm())
                .isEqualTo(ReportedForm.ELEMENTAL);
    }

    @Test
    void chemistryOfCarriesTheNutrientItDescribes() {
        assertThat(Nutrients.chemistryOf(Nutrients.IRON).orElseThrow().nutrient())
                .isEqualTo(Nutrients.IRON);
    }

    @Test
    void anUncataloguedNutrientHasNoDeclaredChemistry() {
        assertThat(Nutrients.chemistryOf(NutrientName.of("molybdenum-dtpa"))).isEmpty();
    }
}
