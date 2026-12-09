package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.insects.lifestage.Hemimetabolous;
import com.naturalist.insects.lifestage.Holometabolous;
import com.naturalist.insects.lifestage.InsectLifeStages;
import com.naturalist.insects.lifestage.Metaboly;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end resolution from the loaded JSON catalog through {@code placedIn} and the tree of life
 * ({@link com.naturalist.library.TreeOfLifeQuery}) to a {@link Metaboly}, and through
 * {@link InsectLifeStages} to the stage-kind list: the catalog's placements, the metaboly declarations on
 * {@code holometabola}, {@code hemiptera} and {@code blattodea}, and the tree's ancestry all line up against
 * real catalog data rather than synthetic fixtures.
 */
class CladePlacementResolutionTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectLifeStages lifeStages;

    @Test
    void battusPhilenorPlacementResolvesToHolometabolyTraitViaTroidini() {
        InsectSpeciesTestEntitySource species =
                nte.getNamed(InsectSpeciesTestEntitySource.class);

        InsectSpeciesInfo battusPhilenor = species
                .getByName(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name)
                .orElseThrow();

        assertThat(battusPhilenor.placedIn()).isEqualTo(CladeName.of("troidini"));

        Optional<Metaboly> resolved = lifeStages.metabolyOf(battusPhilenor.placedIn());

        assertThat(resolved).contains(new Holometabolous());
    }

    @Test
    void battusPhilenorStagesResolveToHolometabolousSequenceViaResolver() {
        InsectSpeciesTestEntitySource species =
                nte.getNamed(InsectSpeciesTestEntitySource.class);

        InsectSpeciesInfo battusPhilenor = species
                .getByName(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name)
                .orElseThrow();

        assertThat(lifeStages.stagesOf(battusPhilenor))
                .containsExactly(
                        LifeStageKind.EGG,
                        LifeStageKind.LARVA,
                        LifeStageKind.PUPA,
                        LifeStageKind.ADULT);
    }

    @Test
    void papilionidaeFamilyStagesResolveToHolometabolousSequenceViaResolver() {
        InsectFamilyTestEntitySource families =
                nte.getNamed(InsectFamilyTestEntitySource.class);

        InsectFamilyInfo papilionidae = families
                .getByName(TestInsectsIdentifiers.InsectFamily.Papilionidae.name)
                .orElseThrow();

        assertThat(lifeStages.stagesOf(papilionidae))
                .containsExactly(
                        LifeStageKind.EGG,
                        LifeStageKind.LARVA,
                        LifeStageKind.PUPA,
                        LifeStageKind.ADULT);
    }

    @Test
    void andrenaGenusStagesResolveToHolometabolousSequenceViaResolver() {
        InsectGenusTestEntitySource genera =
                nte.getNamed(InsectGenusTestEntitySource.class);

        InsectGenusInfo andrena = genera
                .getByName(TestInsectsIdentifiers.InsectGenus.Andrena.name)
                .orElseThrow();

        assertThat(andrena.placedIn()).isEqualTo(CladeName.of("anthophila"));
        assertThat(lifeStages.stagesOf(andrena))
                .containsExactly(
                        LifeStageKind.EGG,
                        LifeStageKind.LARVA,
                        LifeStageKind.PUPA,
                        LifeStageKind.ADULT);
    }

    @Test
    void halictusGenusStagesResolveToHolometabolousSequenceViaResolver() {
        InsectGenusTestEntitySource genera =
                nte.getNamed(InsectGenusTestEntitySource.class);

        InsectGenusInfo halictus = genera
                .getByName(TestInsectsIdentifiers.InsectGenus.Halictus.name)
                .orElseThrow();

        assertThat(halictus.placedIn()).isEqualTo(CladeName.of("anthophila"));
        assertThat(lifeStages.stagesOf(halictus))
                .containsExactly(
                        LifeStageKind.EGG,
                        LifeStageKind.LARVA,
                        LifeStageKind.PUPA,
                        LifeStageKind.ADULT);
    }

    @Test
    void empoascaGenusPlacementResolvesToHemimetabolousTraitViaHemiptera() {
        InsectGenusTestEntitySource genera =
                nte.getNamed(InsectGenusTestEntitySource.class);

        InsectGenusInfo empoasca = genera
                .getByName(TestInsectsIdentifiers.InsectGenus.Empoasca.name)
                .orElseThrow();

        assertThat(empoasca.placedIn()).isEqualTo(CladeName.of("hemiptera"));

        Optional<Metaboly> resolved = lifeStages.metabolyOf(empoasca.placedIn());

        assertThat(resolved).contains(new Hemimetabolous());
    }

    @Test
    void empoascaGenusStagesResolveToHemimetabolousSequenceViaResolver() {
        InsectGenusTestEntitySource genera =
                nte.getNamed(InsectGenusTestEntitySource.class);

        InsectGenusInfo empoasca = genera
                .getByName(TestInsectsIdentifiers.InsectGenus.Empoasca.name)
                .orElseThrow();

        assertThat(lifeStages.stagesOf(empoasca))
                .containsExactly(
                        LifeStageKind.EGG,
                        LifeStageKind.NYMPH,
                        LifeStageKind.ADULT);
    }

    @Test
    void chrysoperlaGenusStagesResolveToHolometabolousSequenceViaResolver() {
        InsectGenusTestEntitySource genera =
                nte.getNamed(InsectGenusTestEntitySource.class);

        InsectGenusInfo chrysoperla = genera
                .getByName(TestInsectsIdentifiers.InsectGenus.Chrysoperla.name)
                .orElseThrow();

        assertThat(chrysoperla.placedIn()).isEqualTo(CladeName.of("holometabola"));
        assertThat(lifeStages.stagesOf(chrysoperla))
                .containsExactly(
                        LifeStageKind.EGG,
                        LifeStageKind.LARVA,
                        LifeStageKind.PUPA,
                        LifeStageKind.ADULT);
    }

    @Test
    void syrphidaeFamilyStagesResolveToHolometabolousSequenceViaResolver() {
        assertFamilyResolvesToHolometabolousStages(
                TestInsectsIdentifiers.InsectFamily.Syrphidae.name,
                CladeName.of("holometabola"));
    }

    @Test
    void carabidaeFamilyStagesResolveToHolometabolousSequenceViaResolver() {
        assertFamilyResolvesToHolometabolousStages(
                TestInsectsIdentifiers.InsectFamily.Carabidae.name,
                CladeName.of("holometabola"));
    }

    @Test
    void tipulidaeFamilyStagesResolveToHolometabolousSequenceViaResolver() {
        assertFamilyResolvesToHolometabolousStages(
                TestInsectsIdentifiers.InsectFamily.Tipulidae.name,
                CladeName.of("holometabola"));
    }

    @Test
    void hesperiidaeFamilyStagesResolveToHolometabolousSequenceViaResolver() {
        assertFamilyResolvesToHolometabolousStages(
                TestInsectsIdentifiers.InsectFamily.Hesperiidae.name,
                CladeName.of("lepidoptera"));
    }

    private void assertFamilyResolvesToHolometabolousStages(
            InsectFamilyName name, CladeName expectedPlacement) {
        InsectFamilyTestEntitySource families =
                nte.getNamed(InsectFamilyTestEntitySource.class);

        InsectFamilyInfo family = families.getByName(name).orElseThrow();

        assertThat(family.placedIn()).isEqualTo(expectedPlacement);
        assertThat(lifeStages.stagesOf(family))
                .containsExactly(
                        LifeStageKind.EGG,
                        LifeStageKind.LARVA,
                        LifeStageKind.PUPA,
                        LifeStageKind.ADULT);
    }

    @Test
    void papilionidaeFamilyRecordCarriesItsCladePlacement() {
        InsectFamilyTestEntitySource families =
                nte.getNamed(InsectFamilyTestEntitySource.class);

        InsectFamilyInfo papilionidae = families
                .getByName(TestInsectsIdentifiers.InsectFamily.Papilionidae.name)
                .orElseThrow();

        assertThat(papilionidae.placedIn()).isEqualTo(CladeName.of("papilionidae"));
    }
}
