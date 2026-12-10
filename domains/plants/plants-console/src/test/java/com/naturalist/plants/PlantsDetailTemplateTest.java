package com.naturalist.plants;

import com.naturalist.ddd.NamedValues;
import com.naturalist.spring.console.ConsoleSliceTemplates;
import gg.jte.TemplateEngine;
import com.naturalist.data.NaturalistTestExtension;
import gg.jte.output.StringOutput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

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
                    .contains("href=\"/eol/lookup?name=");
        }
    }
}
