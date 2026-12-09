package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.insects.lifestage.Hemimetabolous;
import com.naturalist.insects.lifestage.Holometabolous;
import com.naturalist.insects.lifestage.InsectLifeStages;
import com.naturalist.insects.lifestage.Metaboly;
import com.naturalist.library.CladeStep;
import com.naturalist.library.TreeOfLifeQuery;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Acceptance suite for placement-chain monotonicity across the paraphyly
 * fixtures. Asserts that {@code child.placedIn} is a descendant-or-equal
 * of {@code parent.placedIn} in the clade DAG whenever both are non-null.
 * <p>
 * Three fixture lineages exercise non-trivial paths:
 * <ul>
 *   <li>2.1 Drosophila — genus-level paraphyly (decisive case)</li>
 *   <li>2.2 Blattodea/termites — order/family absorption</li>
 *   <li>2.3 Bees within apoid wasps — rank-less clade</li>
 * </ul>
 * Plus the Battus philenor control (clean monophyletic nesting).
 *
 * @see <a href="docs/notes/clade-assignment-investigation/paraphyly-fixtures-spec.md">Spec §6</a>
 */
class ParaphylyPlacementMonotonicityTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectLifeStages lifeStages;

    @Wired
    TreeOfLifeQuery treeOfLifeQuery;

    // -- Utility: DAG-descendant check --

    /**
     * Returns true if {@code candidate} is a descendant-or-equal of
     * {@code ancestor} in the tree of life: {@code ancestor} is on the trail to {@code candidate}.
     */
    private boolean isDescendantOrEqual(CladeName candidate, CladeName ancestor) {
        return treeOfLifeQuery.ancestry(candidate).stream().map(CladeStep::name).toList().contains(ancestor);
    }

    // ===== 2.0 Control — Battus philenor (monophyletic) =====

    @Test
    void control_battusPhilenorPlacedAtTroidini() {
        InsectSpeciesInfo species = loadSpecies(
                TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name);

        assertThat(species.placedIn()).isEqualTo(CladeName.of("troidini"));
    }

    @Test
    void control_troidiniIsDescendantOfHolometabola() {
        assertThat(isDescendantOrEqual(CladeName.of("troidini"), CladeName.of("holometabola"))).isTrue();
    }

    @Test
    void control_battusPhilenorResolvesHolometabolous() {
        InsectSpeciesInfo species = loadSpecies(
                TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name);

        Optional<Metaboly> trait = lifeStages.metabolyOf(species.placedIn());

        assertThat(trait).contains(new Holometabolous());
    }

    // ===== 2.1 Drosophila — genus paraphyly (decisive case) =====

    @Test
    void drosophila_genusPlacedAtDrosophilinae() {
        InsectGenusInfo genus = loadGenus(
                TestInsectsIdentifiers.InsectGenus.Drosophila.name);

        assertThat(genus.placedIn()).isEqualTo(CladeName.of("drosophilinae"));
    }

    @Test
    void drosophila_melanogasterPlacedAtSophophora() {
        InsectSpeciesInfo species = loadSpecies(
                TestInsectsIdentifiers.InsectSpecies.DrosophilaMelanogaster.name);

        assertThat(species.placedIn()).isEqualTo(CladeName.of("sophophora"));
    }

    @Test
    void drosophila_funebrisPlacedAtDrosophilaSensuStricto() {
        InsectSpeciesInfo species = loadSpecies(
                TestInsectsIdentifiers.InsectSpecies.DrosophilaFunebris.name);

        assertThat(species.placedIn()).isEqualTo(CladeName.of("drosophila-sensu-stricto"));
    }

    @Test
    void drosophila_monotonicity_sophohoraDescendantOfDrosophilinae() {
        assertThat(isDescendantOrEqual(CladeName.of("sophophora"), CladeName.of("drosophilinae"))).isTrue();
    }

    @Test
    void drosophila_monotonicity_drosophilaSensuStrictoDescendantOfDrosophilinae() {
        assertThat(isDescendantOrEqual(CladeName.of("drosophila-sensu-stricto"), CladeName.of("drosophilinae")))
                .isTrue();
    }

    @Test
    void drosophila_melanogasterResolvesHolometabolous() {
        InsectSpeciesInfo species = loadSpecies(
                TestInsectsIdentifiers.InsectSpecies.DrosophilaMelanogaster.name);

        Optional<Metaboly> trait = lifeStages.metabolyOf(species.placedIn());

        assertThat(trait).contains(new Holometabolous());
    }

    @Test
    void drosophila_funebrisResolvesHolometabolous() {
        InsectSpeciesInfo species = loadSpecies(
                TestInsectsIdentifiers.InsectSpecies.DrosophilaFunebris.name);

        Optional<Metaboly> trait = lifeStages.metabolyOf(species.placedIn());

        assertThat(trait).contains(new Holometabolous());
    }

    // ===== 2.2 Blattodea/termites — order absorption =====

    @Test
    void blattodea_orderPlacedAtBlattodea() {
        InsectOrderInfo order = loadOrder(
                TestInsectsIdentifiers.InsectOrder.Blattodea.name);

        assertThat(order.placedIn()).isEqualTo(CladeName.of("blattodea"));
    }

    @Test
    void blattodea_periplanetaAmericanaPlacedAtBlattodea() {
        InsectSpeciesInfo species = loadSpecies(
                TestInsectsIdentifiers.InsectSpecies.PeriplanetaAmericana.name);

        assertThat(species.placedIn()).isEqualTo(CladeName.of("blattodea"));
    }

    @Test
    void blattodea_reticulitermesHesperusPlacedAtTermitoidae() {
        InsectSpeciesInfo species = loadSpecies(
                TestInsectsIdentifiers.InsectSpecies.ReticulitermesHesperus.name);

        assertThat(species.placedIn()).isEqualTo(CladeName.of("termitoidae"));
    }

    @Test
    void blattodea_monotonicity_termitoidaeDescendantOfBlattodea() {
        assertThat(isDescendantOrEqual(CladeName.of("termitoidae"), CladeName.of("blattodea"))).isTrue();
    }

    @Test
    void blattodea_periplanetaAmericanaResolvesHemimetabolous() {
        InsectSpeciesInfo species = loadSpecies(
                TestInsectsIdentifiers.InsectSpecies.PeriplanetaAmericana.name);

        Optional<Metaboly> trait = lifeStages.metabolyOf(species.placedIn());

        assertThat(trait).contains(new Hemimetabolous());
    }

    @Test
    void blattodea_reticulitermesHesperusResolvesHemimetabolous() {
        InsectSpeciesInfo species = loadSpecies(
                TestInsectsIdentifiers.InsectSpecies.ReticulitermesHesperus.name);

        Optional<Metaboly> trait = lifeStages.metabolyOf(species.placedIn());

        assertThat(trait).contains(new Hemimetabolous());
    }

    // ===== 2.3 Bees within apoid wasps — rank-less clade =====

    @Test
    void bees_apidaeFamilyPlacedAtAnthophila() {
        InsectFamilyInfo family = loadFamily(
                TestInsectsIdentifiers.InsectFamily.Apidae.name);

        assertThat(family.placedIn()).isEqualTo(CladeName.of("anthophila"));
    }

    @Test
    void bees_crabronidaeFamilyPlacedAtApoidea() {
        InsectFamilyInfo family = loadFamily(
                TestInsectsIdentifiers.InsectFamily.Crabronidae.name);

        assertThat(family.placedIn()).isEqualTo(CladeName.of("apoidea"));
    }

    @Test
    void bees_monotonicity_anthophilaDescendantOfApoidea() {
        assertThat(isDescendantOrEqual(CladeName.of("anthophila"), CladeName.of("apoidea"))).isTrue();
    }

    @Test
    void bees_apidaeResolvesHolometabolous() {
        InsectFamilyInfo family = loadFamily(
                TestInsectsIdentifiers.InsectFamily.Apidae.name);

        Optional<Metaboly> trait = lifeStages.metabolyOf(family.placedIn());

        assertThat(trait).contains(new Holometabolous());
    }

    @Test
    void bees_crabronidaeResolvesHolometabolous() {
        InsectFamilyInfo family = loadFamily(
                TestInsectsIdentifiers.InsectFamily.Crabronidae.name);

        Optional<Metaboly> trait = lifeStages.metabolyOf(family.placedIn());

        assertThat(trait).contains(new Holometabolous());
    }

    // -- Helpers --

    private InsectOrderInfo loadOrder(InsectOrderName name) {
        return nte.getNamed(InsectOrderTestEntitySource.class)
                .getByName(name).orElseThrow();
    }

    private InsectFamilyInfo loadFamily(InsectFamilyName name) {
        return nte.getNamed(InsectFamilyTestEntitySource.class)
                .getByName(name).orElseThrow();
    }

    private InsectGenusInfo loadGenus(InsectGenusName name) {
        return nte.getNamed(InsectGenusTestEntitySource.class)
                .getByName(name).orElseThrow();
    }

    private InsectSpeciesInfo loadSpecies(InsectSpeciesName name) {
        return nte.getNamed(InsectSpeciesTestEntitySource.class)
                .getByName(name).orElseThrow();
    }
}
