package com.naturalist.plants;

import com.naturalist.ddd.NamedValues;
import com.naturalist.spring.console.ConsoleSliceTemplates;
import gg.jte.TemplateEngine;
import com.naturalist.data.NaturalistTestExtension;
import gg.jte.output.StringOutput;
import com.naturalist.authority.eol.EolPageId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Smoke test for {@code plants/detail.jte}. Renders every catalogued
 * plant through the template — every nullable branch and every nested
 * tree node executes against real data, catching api drift.
 */
class PlantsDetailTemplateTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void detail_rendersEveryPlantWithoutError() {
        TemplateEngine template = ConsoleSliceTemplates.create();
        for (PlantSpecies plant : nte.getNamed(PlantSpeciesTestEntitySource.class).entityStream().toList()) {
            StringOutput output = new StringOutput();
            template.render("plants/detail.jte", Map.of("plant", plant), output);
            assertThat(output.toString())
                    .as("rendered output for %s", NamedValues.value(plant.name()))
                    .isNotBlank()
                    .contains(plant.eolPage() == null ? "href=\"/eol/lookup?name="
                            : "href=\"/eol/pages/" + NamedValues.value(plant.eolPage()) + "\"");
        }
    }

    @Test
    void detail_withAnEolPage_linksToTheFactsOnThatPage() {
        PlantSpecies plant = nte.getNamed(PlantSpeciesTestEntitySource.class).entityStream().findFirst().orElseThrow()
                .withEolPage(EolPageId.of("1115745"));
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render("plants/detail.jte", Map.of("plant", plant), output);

        assertThat(output.toString()).contains("href=\"/eol/pages/1115745\"").doesNotContain("/eol/lookup");
    }

    @Test
    void detail_namesAPartItCouldNotShow() {
        PlantSpecies record = nte.getNamed(PlantSpeciesTestEntitySource.class).entityStream().findFirst().orElseThrow();
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render("plants/detail.jte",
                Map.of("plant", record, "unshownParts", List.of("lineage (Family \u2014 Not A Slug)")), output);

        assertThat(output.toString()).contains("could not be shown just now: lineage (Family \u2014 Not A Slug).");
    }
}
