package com.naturalist.soil.catalog;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.inmem.CatalogAssembly;
import com.naturalist.chemistry.ChemistryTestContext;
import com.naturalist.chemistry.TestChemistryIdentifiers;
import com.naturalist.chemistry.element.ElementName;
import com.naturalist.chemistry.element.ElementTestEntitySource;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.soil.observation.NutrientName;
import com.naturalist.soil.observation.Nutrients;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class NutrientChemistryLinksTest {

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    private static final EntityRefLinker LINKER = ref ->
            ref.name() instanceof ElementName n ? "/chemistry/elements/" + NamedValues.value(n) : null;

    /** The catalog assembled from what chemistry adds to it. */
    private Catalog chemistry() {
        return CatalogAssembly.from(ChemistryTestContext.create(nte).catalogContribution());
    }

    private NutrientChemistryLinks links() {
        return NutrientChemistryLinks.of(chemistry(), LINKER);
    }

    @Test
    void linksBothCalciumFractionsToTheCalciumElement() {
        NutrientChemistryLinks links = links();

        assertThat(links.linkFor(Nutrients.CALCIUM_EXCHANGEABLE))
                .isEqualTo("/chemistry/elements/calcium");
        assertThat(links.linkFor(Nutrients.CALCIUM_SOLUBLE))
                .isEqualTo("/chemistry/elements/calcium");
    }

    @Test
    void linksAnOxideEquivalentToItsElement() {
        assertThat(links().linkFor(Nutrients.PHOSPHORUS_P2O5))
                .isEqualTo("/chemistry/elements/phosphorus");
    }

    @Test
    void returnsNullWhenTheCatalogOwnsNoSuchSlug() {
        // The element is declared by soil but absent from chemistry — plain text, no 404.
        nte.getNamed(ElementTestEntitySource.class).delete(Set.of(TestChemistryIdentifiers.Elements.B));

        assertThat(links().linkFor(Nutrients.BORON)).isNull();
    }

    @Test
    void returnsNullForANutrientWithNoDeclaredChemistry() {
        assertThat(links().linkFor(NutrientName.of("molybdenum-dtpa"))).isNull();
    }

    @Test
    void returnsNullWhenNoLinkerOwnsTheRef() {
        NutrientChemistryLinks links = NutrientChemistryLinks.of(chemistry(), ref -> null);

        assertThat(links.linkFor(Nutrients.CALCIUM_SOLUBLE)).isNull();
    }

    @Test
    void titleNamesTheSubstanceAndTheReportedForm() {
        NutrientChemistryLinks links = links();

        assertThat(links.titleFor(Nutrients.PHOSPHORUS_P2O5))
                .isEqualTo("phosphorus — reported as an oxide equivalent");
        assertThat(links.titleFor(Nutrients.SULFATE))
                .isEqualTo("sulfur — reported as an ion");
    }

    @Test
    void titleIsEmptyForANutrientWithNoDeclaredChemistry() {
        assertThat(links().titleFor(NutrientName.of("molybdenum-dtpa"))).isEmpty();
    }

    @Test
    void anUnreadableNutrientIsAnsweredAsNoLinkAndNoTitle() {
        NutrientChemistryLinks links = links();

        assertThat(links.linkFor(null)).isNull();
        assertThat(links.titleFor(null)).isEmpty();
    }

    @Test
    void noneLinksNothing() {
        assertThat(NutrientChemistryLinks.none().linkFor(Nutrients.CALCIUM_SOLUBLE)).isNull();
        assertThat(NutrientChemistryLinks.none().titleFor(Nutrients.CALCIUM_SOLUBLE)).isEmpty();
    }
}
