package com.naturalist.plants;

import com.naturalist.ddd.NamedValues;
import com.naturalist.spring.console.ConsoleSliceTemplates;
import gg.jte.TemplateEngine;
import com.naturalist.data.NaturalistTestExtension;
import gg.jte.output.StringOutput;
import com.naturalist.authority.eol.EolPageId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Smoke test for {@code plants/genera/detail.jte}. Renders every catalogued
 * genus, with and without a resolvable parent family, so the nullable
 * {@code family} branch executes.
 */
class PlantsGenusDetailTemplateTest {

    @RegisterExtension
    private final NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void genusDetail_rendersEveryGenusWithItsFamily() {
        TemplateEngine template = ConsoleSliceTemplates.create();
        Map<String, PlantFamily> families = new HashMap<>();
        nte.getNamed(PlantFamilyTestEntitySource.class).entityStream()
                .forEach(f -> families.put(NamedValues.value(f.name()), f));

        for (PlantGenus genus : nte.getNamed(PlantGenusTestEntitySource.class).entityStream().toList()) {
            Map<String, Object> params = new HashMap<>();
            params.put("genus", genus);
            params.put("family", families.get(NamedValues.value(genus.familyName())));
            StringOutput output = new StringOutput();
            template.render("plants/genera/detail.jte", params, output);
            assertThat(output.toString())
                    .as("rendered output for %s", NamedValues.value(genus.name()))
                    .isNotBlank();
        }
    }

    @Test
    void genusDetail_linksUpToItsParentFamily() {
        TemplateEngine template = ConsoleSliceTemplates.create();
        PlantGenus thymus = nte.getNamed(PlantGenusTestEntitySource.class).entityStream()
                .filter(g -> NamedValues.value(g.name()).equals("thymus"))
                .findFirst()
                .orElseThrow();

        Map<String, Object> params = new HashMap<>();
        params.put("genus", thymus);
        params.put("family", null);
        StringOutput output = new StringOutput();
        template.render("plants/genera/detail.jte", params, output);

        // The upward link works off the genus's own typed FK, so it renders
        // even when the parent record was not loaded.
        assertThat(output.toString()).contains("/plants/families/lamiaceae")
                .contains("href=\"/eol/pages/" + NamedValues.value(thymus.eolPage()) + "\"");
    }

    @Test
    void genusDetail_withoutAnEolPage_linksToTheLookupByName() {
        PlantGenus thymus = nte.getNamed(PlantGenusTestEntitySource.class).entityStream()
                .filter(g -> NamedValues.value(g.name()).equals("thymus"))
                .findFirst().orElseThrow().withEolPage(null);
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render("plants/genera/detail.jte", Map.of("genus", thymus), output);

        assertThat(output.toString()).contains("href=\"/eol/lookup?name=Thymus&amp;rank=genus\"");
    }

    @Test
    void genusDetail_withAnEolPage_linksToTheFactsOnThatPage() {
        PlantGenus genus = nte.getNamed(PlantGenusTestEntitySource.class).entityStream().findFirst().orElseThrow()
                .withEolPage(EolPageId.of("47150398"));
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render("plants/genera/detail.jte", Map.of("genus", genus), output);

        assertThat(output.toString()).contains("href=\"/eol/pages/47150398\"").doesNotContain("/eol/lookup");
    }

    @Test
    void genusDetail_rendersMemberSpeciesWhenPresent() {
        TemplateEngine template = ConsoleSliceTemplates.create();
        PlantGenus trifolium = nte.getNamed(PlantGenusTestEntitySource.class).entityStream()
                .filter(g -> NamedValues.value(g.name()).equals("trifolium"))
                .findFirst()
                .orElseThrow();
        List<PlantTaxonView> children = nte.getNamed(PlantSpeciesTestEntitySource.class).entityStream()
                .filter(s -> trifolium.name().equals(s.genusName()))
                .map(s -> (PlantTaxonView) PlantTaxonView.SpeciesView.of(s))
                .toList();

        Map<String, Object> params = new HashMap<>();
        params.put("genus", trifolium);
        params.put("family", null);
        params.put("children", children);
        StringOutput output = new StringOutput();
        template.render("plants/genera/detail.jte", params, output);

        assertThat(output.toString())
                .contains("/plants/trifolium-incarnatum")
                .contains("/plants/trifolium-repens")
                .doesNotContain("No species catalogued");
    }

    @Test
    void genusDetail_namesAPartItCouldNotShow() {
        PlantGenus record = nte.getNamed(PlantGenusTestEntitySource.class).entityStream().findFirst().orElseThrow();
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render("plants/genera/detail.jte",
                Map.of("genus", record, "unshownParts", List.of("lineage (Family \u2014 Not A Slug)")), output);

        assertThat(output.toString()).contains("could not be shown just now: lineage (Family \u2014 Not A Slug).");
    }
}
