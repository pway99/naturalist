package com.naturalist.chemistry;

import com.naturalist.ddd.NamedValues;
import com.naturalist.spring.console.ConsoleSliceTemplates;
import gg.jte.TemplateEngine;
import com.naturalist.chemistry.compound.Compound;
import com.naturalist.chemistry.compound.CompoundTestEntitySource;
import com.naturalist.data.NaturalistTestExtension;
import gg.jte.output.StringOutput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Smoke test for {@code chemistry/detail.jte}. Renders every catalogued
 * compound through the template — every nullable branch and every nested
 * tree node executes against real data, catching api drift in any profile.
 */
class ChemistryDetailTemplateTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void detail_rendersEveryCompoundWithoutError() {
        TemplateEngine template = ConsoleSliceTemplates.create();
        for (Compound compound : nte.getNamed(CompoundTestEntitySource.class).entityStream().toList()) {
            StringOutput output = new StringOutput();
            template.render("chemistry/detail.jte", Map.of("compound", compound), output);
            assertThat(output.toString())
                    .as("rendered output for %s", NamedValues.value(compound.name()))
                    .isNotBlank();
        }
    }

    /** Formic acid was catalogued in Fahrenheit: effective from 50, best at 65, safe up to 85. */
    @Test
    void detail_showsTemperaturesInFahrenheit() {
        Compound formicAcid = nte.getNamed(CompoundTestEntitySource.class).entityStream()
                .filter(c -> NamedValues.value(c.name()).equals("formic-acid"))
                .findFirst().orElseThrow();
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render("chemistry/detail.jte", Map.of("compound", formicAcid), output);

        assertThat(output.toString().replaceAll("\\s+", " "))
                .contains("Min effective temp:</strong> 50 °F", "Optimal temp:</strong> 65 °F",
                        "Max safe temp:</strong> 85 °F", "Min application temp:</strong> 50 °F",
                        "Max application temp:</strong> 85 °F");
    }

    @Test
    void detail_withoutADepiction_hasNeitherADrawingNorTabs() {
        // every catalogued compound has a stored depiction, so the controller never renders this branch from the
        // catalog; the template is checked directly with hasDepiction left at its default, false
        Compound urea = nte.getNamed(CompoundTestEntitySource.class).entityStream()
                .filter(c -> NamedValues.value(c.name()).equals("urea"))
                .findFirst().orElseThrow();
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render("chemistry/detail.jte", Map.of("compound", urea), output);

        String html = output.toString();
        assertThat(html).doesNotContain("depiction.svg");
        assertThat(html).doesNotContain("data-structure-url");
        assertThat(html).doesNotContain("role=\"tablist\"");
    }

    @Test
    void detail_linksConstituentElementsThatAreCatalogued() {
        Compound gypsum = nte.getNamed(CompoundTestEntitySource.class).entityStream()
                .filter(c -> NamedValues.value(c.name()).equals("calcium-sulfate-dihydrate"))
                .findFirst().orElseThrow();
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render("chemistry/detail.jte",
                Map.of("compound", gypsum,
                        "linkableElements", Set.of("calcium", "sulfur", "oxygen", "hydrogen")),
                output);

        String html = output.toString();
        assertThat(html).contains("/chemistry/elements/calcium");
        assertThat(html).contains("/chemistry/elements/sulfur");
        assertThat(html).contains("Calcium");
    }

    @Test
    void detail_leavesUncataloguedElementsAsPlainText() {
        Compound gypsum = nte.getNamed(CompoundTestEntitySource.class).entityStream()
                .filter(c -> NamedValues.value(c.name()).equals("calcium-sulfate-dihydrate"))
                .findFirst().orElseThrow();
        StringOutput output = new StringOutput();

        // Only calcium is catalogued: sulfur, oxygen and hydrogen must not become links.
        ConsoleSliceTemplates.create().render("chemistry/detail.jte",
                Map.of("compound", gypsum, "linkableElements", Set.of("calcium")),
                output);

        String html = output.toString();
        assertThat(html).contains("/chemistry/elements/calcium");
        assertThat(html).doesNotContain("/chemistry/elements/sulfur");
        assertThat(html).contains("Sulfur");
    }
}
