package com.naturalist.insects.lifestage;

import com.naturalist.RandomValue;
import com.naturalist.clades.CladeName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.fieldnotes.Description;
import com.naturalist.insects.InsectFamilyInfo;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectGenusInfo;
import com.naturalist.insects.InsectGenusName;
import com.naturalist.insects.InsectOrderInfo;
import com.naturalist.insects.InsectOrderName;
import com.naturalist.insects.InsectSpeciesInfo;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.LifeStageKind;
import com.naturalist.test.context.Wired;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;
import com.naturalist.taxonomy.TaxonomicOrder;
import com.naturalist.taxonomy.TaxonomicSpecies;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class InsectLifeStagesTest {

    private static final List<LifeStageKind> HOLOMETABOLOUS_STAGES = List.of(
            LifeStageKind.EGG,
            LifeStageKind.LARVA,
            LifeStageKind.PUPA,
            LifeStageKind.ADULT);

    private static final List<LifeStageKind> HEMIMETABOLOUS_STAGES = List.of(
            LifeStageKind.EGG,
            LifeStageKind.NYMPH,
            LifeStageKind.ADULT);

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectLifeStages lifeStages;

    @Test
    void stagesOfSpeciesPlacedInPapilionidaeReturnsHolometabolousStages() {
        InsectSpeciesInfo species = speciesWithPlacedIn(CladeName.of("papilionidae"));

        assertThat(lifeStages.stagesOf(species))
                .containsExactlyElementsOf(HOLOMETABOLOUS_STAGES);
    }

    @Test
    void stagesOfUnplacedSpeciesReturnsEmptyList() {
        InsectSpeciesInfo species = speciesWithPlacedIn(null);

        assertThat(lifeStages.stagesOf(species)).isEmpty();
    }

    @Test
    void stagesOfGenusPlacedInPapilionidaeReturnsHolometabolousStages() {
        InsectGenusInfo genus = genusWithPlacedIn(CladeName.of("papilionidae"));

        assertThat(lifeStages.stagesOf(genus))
                .containsExactlyElementsOf(HOLOMETABOLOUS_STAGES);
    }

    @Test
    void stagesOfUnplacedGenusReturnsEmptyList() {
        InsectGenusInfo genus = genusWithPlacedIn(null);

        assertThat(lifeStages.stagesOf(genus)).isEmpty();
    }

    @Test
    void stagesOfFamilyPlacedInPapilionidaeReturnsHolometabolousStages() {
        InsectFamilyInfo family = familyWithPlacedIn(CladeName.of("papilionidae"));

        assertThat(lifeStages.stagesOf(family))
                .containsExactlyElementsOf(HOLOMETABOLOUS_STAGES);
    }

    @Test
    void stagesOfUnplacedFamilyReturnsEmptyList() {
        InsectFamilyInfo family = familyWithPlacedIn(null);

        assertThat(lifeStages.stagesOf(family)).isEmpty();
    }

    @Test
    void stagesOfWalkUpUsesSpeciesPlacementWhenSet() {
        InsectSpeciesInfo species = speciesWithPlacedIn(CladeName.of("papilionidae"));

        assertThat(lifeStages.stagesOf(species, null, null, null))
                .containsExactlyElementsOf(HOLOMETABOLOUS_STAGES);
    }

    @Test
    void stagesOfWalkUpPrefersCloserParentWhenSpeciesUnplaced() {
        InsectSpeciesInfo species = speciesWithPlacedIn(null);
        InsectGenusInfo genus = genusWithPlacedIn(CladeName.of("papilionidae"));
        InsectFamilyInfo family = familyWithPlacedIn(null);
        InsectOrderInfo order = orderWithPlacedIn(null);

        assertThat(lifeStages.stagesOf(species, genus, family, order))
                .containsExactlyElementsOf(HOLOMETABOLOUS_STAGES);
    }

    @Test
    void stagesOfWalkUpUsesFamilyPlacementWhenSpeciesAndGenusUnplaced() {
        InsectSpeciesInfo species = speciesWithPlacedIn(null);
        InsectGenusInfo genus = genusWithPlacedIn(null);
        InsectFamilyInfo family = familyWithPlacedIn(CladeName.of("papilionidae"));
        InsectOrderInfo order = orderWithPlacedIn(null);

        assertThat(lifeStages.stagesOf(species, genus, family, order))
                .containsExactlyElementsOf(HOLOMETABOLOUS_STAGES);
    }

    @Test
    void stagesOfWalkUpUsesOrderPlacementWhenSpeciesGenusFamilyUnplaced() {
        InsectSpeciesInfo species = speciesWithPlacedIn(null);
        InsectGenusInfo genus = genusWithPlacedIn(null);
        InsectFamilyInfo family = familyWithPlacedIn(null);
        InsectOrderInfo order = orderWithPlacedIn(CladeName.of("papilionidae"));

        assertThat(lifeStages.stagesOf(species, genus, family, order))
                .containsExactlyElementsOf(HOLOMETABOLOUS_STAGES);
    }

    @Test
    void stagesOfWalkUpReturnsEmptyWhenNoRankIsPlaced() {
        InsectSpeciesInfo species = speciesWithPlacedIn(null);
        InsectGenusInfo genus = genusWithPlacedIn(null);
        InsectFamilyInfo family = familyWithPlacedIn(null);
        InsectOrderInfo order = orderWithPlacedIn(null);

        assertThat(lifeStages.stagesOf(species, genus, family, order)).isEmpty();
    }

    @Test
    void stagesOfWalkUpResolvesHemimetabolousFromFamilyPlacement() {
        InsectSpeciesInfo species = speciesWithPlacedIn(null);
        InsectGenusInfo genus = genusWithPlacedIn(null);
        InsectFamilyInfo family = familyWithPlacedIn(CladeName.of("hemiptera"));
        InsectOrderInfo order = orderWithPlacedIn(null);

        assertThat(lifeStages.stagesOf(species, genus, family, order))
                .containsExactlyElementsOf(HEMIMETABOLOUS_STAGES);
    }

    @Test
    void stagesOfWalkUpAcceptsNullParentsWhenSpeciesPlacedIn() {
        InsectSpeciesInfo species = speciesWithPlacedIn(CladeName.of("papilionidae"));

        // Identical call shape to Task 2's pilot — kept as a separate test
        // to document the nullable-parents contract independently from the
        // precedence assertion the pilot is responsible for.
        assertThat(lifeStages.stagesOf(species, null, null, null))
                .containsExactlyElementsOf(HOLOMETABOLOUS_STAGES);
    }

    @Test
    void stagesOfWalkUpReturnsEmptyWhenSpeciesUnplacedAndParentsNull() {
        InsectSpeciesInfo species = speciesWithPlacedIn(null);

        assertThat(lifeStages.stagesOf(species, null, null, null)).isEmpty();
    }

    private static InsectOrderInfo orderWithPlacedIn(@Nullable CladeName placedIn) {
        return new InsectOrderInfo(
                InsectOrderName.of("lepidoptera"),
                TaxonomicOrder.of("Lepidoptera"),
                description(),
                Set.of(),
                placedIn, null);
    }

    private static InsectFamilyInfo familyWithPlacedIn(@Nullable CladeName placedIn) {
        return new InsectFamilyInfo(
                InsectFamilyName.of("papilionidae"),
                InsectOrderName.of("lepidoptera"),
                TaxonomicFamily.of("Papilionidae"),
                description(),
                Set.of(),
                placedIn, null);
    }

    private static InsectGenusInfo genusWithPlacedIn(@Nullable CladeName placedIn) {
        return new InsectGenusInfo(
                InsectGenusName.of("battus"),
                InsectFamilyName.of("papilionidae"),
                TaxonomicGenus.of("Battus"),
                description(),
                Set.of(),
                placedIn, null);
    }

    private static InsectSpeciesInfo speciesWithPlacedIn(@Nullable CladeName placedIn) {
        return new InsectSpeciesInfo(
                InsectSpeciesName.of("battus-philenor"),
                InsectGenusName.of("battus"),
                TaxonomicSpecies.of("philenor"),
                description(),
                Set.of(),
                null,
                placedIn,
                null, null, null, null, null, null, null, null);
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }

    // ----- a null subject answers empty and is counted -----

    @Test
    void stagesOf_aNullSubject_answersEmptyWithoutThrowing_andIsCounted() {
        assertThat(lifeStages.stagesOf((InsectSpeciesInfo) null)).isEmpty();
        assertThat(lifeStages.stagesOf((InsectGenusInfo) null)).isEmpty();
        assertThat(lifeStages.stagesOf((InsectFamilyInfo) null)).isEmpty();
        assertThat(lifeStages.stagesOf(null, null, null, null)).isEmpty();

        assertThat(nte.counts().violations("InsectLifeStages.stagesOf.species")).hasSize(2);
        assertThat(nte.counts().violations("InsectLifeStages.stagesOf.genus")).hasSize(1);
        assertThat(nte.counts().violations("InsectLifeStages.stagesOf.family")).hasSize(1);
    }

    // ----- a placement the tree cannot resolve answers empty and is counted -----

    @Test
    void stagesOf_aPlacementTheTreeDoesNotKnow_answersEmpty_andIsCounted() {
        InsectGenusInfo genus = genusWithPlacedIn(CladeName.of("unobtainium-clade"));

        assertThat(lifeStages.stagesOf(genus)).isEmpty();
        assertThat(nte.counts().violations("InsectLifeStages.stagesOf.placedInIsKnown")).hasSize(1);
    }

    @Test
    void stagesOf_aPlacementThatIsNoCladeName_answersEmpty_andIsCounted() {
        InsectFamilyInfo family = familyWithPlacedIn(CladeName.of("Not A Slug"));

        assertThat(lifeStages.stagesOf(family)).isEmpty();
        assertThat(nte.counts().violations("InsectLifeStages.stagesOf.family.placedIn")).hasSize(1);
    }

    @Test
    void stagesOf_aSpeciesBrokenOutsideItsPlacement_keepsItsStages() {
        InsectSpeciesInfo undescribed = new InsectSpeciesInfo(
                InsectSpeciesName.of("battus-philenor"),
                InsectGenusName.of("battus"),
                TaxonomicSpecies.of("philenor"),
                null,
                Set.of(),
                null,
                CladeName.of("papilionidae"),
                null, null, null, null, null, null, null, null);

        assertThat(lifeStages.stagesOf(undescribed)).containsExactlyElementsOf(HOLOMETABOLOUS_STAGES);
        assertThat(lifeStages.stagesOf(undescribed, null, null, null))
                .containsExactlyElementsOf(HOLOMETABOLOUS_STAGES);
    }

    @Test
    void stagesOf_nearestDeclaringCladeWins() {
        // termitoidae sits under blattodea (hemimetabolous); lepidoptera under holometabola
        assertThat(lifeStages.stagesOf(familyWithPlacedIn(CladeName.of("termitoidae"))))
                .containsExactlyElementsOf(HEMIMETABOLOUS_STAGES);
        assertThat(lifeStages.stagesOf(familyWithPlacedIn(CladeName.of("lepidoptera"))))
                .containsExactlyElementsOf(HOLOMETABOLOUS_STAGES);
    }

    @Test
    void stagesOf_aCladeWithNoMetabolyUpItsAncestry_answersEmpty() {
        assertThat(lifeStages.stagesOf(familyWithPlacedIn(CladeName.of("insecta")))).isEmpty();
    }
}
