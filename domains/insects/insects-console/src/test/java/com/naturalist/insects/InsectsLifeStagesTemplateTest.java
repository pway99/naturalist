package com.naturalist.insects;

import com.naturalist.ddd.NamedValues;
import com.naturalist.insects.lifestage.InsectLifeStageTestEntitySource;
import com.naturalist.insects.lifestage.LifeStage;
import com.naturalist.spring.console.ConsoleSliceTemplates;

import com.naturalist.data.NaturalistTestExtension;
import gg.jte.output.StringOutput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code life-stages.jte} heads a species with no common name the way {@code detail.jte} does, and the facts of a stage
 * ({@code stageFacts.jte}, which both pages draw) say its chemistry role in words.
 */
class InsectsLifeStagesTemplateTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void lifeStages_speciesWithoutCommonName_headsWithTheBinomialNotTheSlug() {
        InsectSpeciesInfo species = nte.getNamed(InsectSpeciesTestEntitySource.class)
                .getByName(TestInsectsIdentifiers.InsectSpecies.DrosophilaFunebris.name).orElseThrow();
        InsectGenusInfo genus = nte.getNamed(InsectGenusTestEntitySource.class).getByName(species.genusName()).orElseThrow();
        InsectFamilyInfo family = nte.getNamed(InsectFamilyTestEntitySource.class).getByName(genus.familyName()).orElseThrow();
        InsectOrderInfo order = nte.getNamed(InsectOrderTestEntitySource.class).getByName(family.orderName()).orElseThrow();
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render(
                "insects/life-stages.jte",
                Map.of("species", species, "genus", genus, "family", family, "order", order,
                        "stages", List.of()),
                output);

        assertThat(species.commonNames()).isEmpty();
        assertThat(output.toString()).contains("<h1>" + species.binomial(genus) + "</h1>")
                .doesNotContain("<h1>" + NamedValues.value(species.name()) + "</h1>");
    }

    @Test
    void stageFacts_aStageWithItsChemistryDescribed_showsItsPartsAtOneDepth() {
        String html = stageFacts(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.LifeStages.Larva);

        assertThat(html).contains("ACQUISITION", "Primary sequestration site.", "aristolochic-acid-ii",
                "a process called sequestration")
                .doesNotContain("StageChemistryRole[", "Description[", "The caterpillar eats leaves that taste horrible");
    }

    @Test
    void stageFacts_aStageWhoseChemistryNobodyDescribed_saysNothingOfIt() {
        String html = stageFacts(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.LifeStages.Egg);

        assertThat(html).contains("MATERNAL_TRANSFER").doesNotContain("StageChemistryRole[", "null");
    }

    private String stageFacts(LifeStageName name) {
        LifeStage stage = nte.getNamed(InsectLifeStageTestEntitySource.class).getByName(name).orElseThrow();
        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render("insects/stageFacts.jte", Map.of("stage", stage), output);
        return output.toString();
    }
}
