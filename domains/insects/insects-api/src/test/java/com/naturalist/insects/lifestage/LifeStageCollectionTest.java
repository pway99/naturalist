package com.naturalist.insects.lifestage;

import com.naturalist.RandomValue;
import com.naturalist.fieldnotes.Description;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.LifeStageKind;
import com.naturalist.insects.LifeStageName;
import com.naturalist.insects.lifestage.InsectLifeStageEntityCollections.LifeStageCollection;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LifeStageCollectionTest {

    private static final InsectSpeciesName SPECIES = InsectSpeciesName.of("battus-philenor");

    @Test
    void orderedBy_followsTheGivenSequence() {
        LifeStageCollection stages = LifeStageCollection.of(
                List.of(stage(LifeStageKind.ADULT), stage(LifeStageKind.EGG), stage(LifeStageKind.LARVA)));

        LifeStageCollection ordered = stages.orderedBy(
                List.of(LifeStageKind.EGG, LifeStageKind.LARVA, LifeStageKind.PUPA, LifeStageKind.ADULT));

        assertThat(ordered.stream().map(LifeStage::kind))
                .containsExactly(LifeStageKind.EGG, LifeStageKind.LARVA, LifeStageKind.ADULT);
    }

    @Test
    void orderedBy_unknownKindsFallBackToEnumOrder() {
        LifeStageCollection stages = LifeStageCollection.of(
                List.of(stage(LifeStageKind.ADULT), stage(LifeStageKind.EGG), stage(LifeStageKind.LARVA)));

        LifeStageCollection ordered = stages.orderedBy(List.of());

        assertThat(ordered.stream().map(LifeStage::kind))
                .containsExactly(LifeStageKind.EGG, LifeStageKind.LARVA, LifeStageKind.ADULT);
    }

    @Test
    void armourDescription_writtenOnTwoStages_isTheFirstInLifeOrder() {
        LifeStageCollection stages = LifeStageCollection.of(List.of(
                larva(role(StageChemistryRole.Role.ACQUISITION, text("larva armour"))),
                egg(role(StageChemistryRole.Role.MATERNAL_TRANSFER, text("egg armour")))));

        assertThat(stages.armourDescription()).contains(text("egg armour"));
    }

    @Test
    void armourDescription_notWritten_isTheAcquiringStagesDescription() {
        LifeStageCollection stages = LifeStageCollection.of(List.of(
                egg(role(StageChemistryRole.Role.MATERNAL_TRANSFER, null)),
                larva(role(StageChemistryRole.Role.ACQUISITION, null))));

        assertThat(stages.armourDescription()).contains(text("larva"));
    }

    @Test
    void armourDescription_notWrittenAndNoneAcquires_isTheFirstStagesDescription() {
        LifeStageCollection stages = LifeStageCollection.of(List.of(
                larva(role(StageChemistryRole.Role.RETENTION, null)),
                egg(role(StageChemistryRole.Role.MATERNAL_TRANSFER, null))));

        assertThat(stages.armourDescription()).contains(text("egg"));
    }

    @Test
    void armourDescription_leavesOutAStageWithoutAChemistryRole() {
        LifeStageCollection stages = LifeStageCollection.of(List.of(
                egg(null), larva(role(StageChemistryRole.Role.RETENTION, null))));

        assertThat(stages.armourDescription()).contains(text("larva"));
    }

    @Test
    void armourDescription_noStageHasAChemistryRole_isEmpty() {
        assertThat(LifeStageCollection.of(List.of(egg(null), larva(null))).armourDescription()).isEmpty();
        assertThat(LifeStageCollection.empty().armourDescription()).isEmpty();
    }

    private static LifeStage egg(@Nullable StageChemistryRole role) {
        return new EggStage(LifeStageName.of(SPECIES, LifeStageKind.EGG), SPECIES, null, null, role, text("egg"),
                null, null, null);
    }

    private static LifeStage larva(@Nullable StageChemistryRole role) {
        return new LarvaStage(LifeStageName.of(SPECIES, LifeStageKind.LARVA), SPECIES, null, null, role, text("larva"),
                null, List.of(), List.of(), null, null);
    }

    private static StageChemistryRole role(StageChemistryRole.Role role, @Nullable Description armour) {
        return new StageChemistryRole(role, null, List.of(), armour);
    }

    private static Description text(String words) {
        return new Description(words + " 1", words + " 2", words + " 3", words + " 4");
    }

    // Phenology, habitat and chemistry are irrelevant to ordering, so they stay null here.
    private static LifeStage stage(LifeStageKind kind) {
        LifeStageName name = LifeStageName.of(SPECIES, kind);
        Description description = new Description(
                RandomValue.string(), RandomValue.string(), RandomValue.string(), RandomValue.string());
        return switch (kind) {
            case EGG -> new EggStage(name, SPECIES, null, null, null, description, null, null, null);
            case LARVA -> new LarvaStage(name, SPECIES, null, null, null, description,
                    null, List.of(), List.of(), null, null);
            case PUPA -> new PupaStage(name, SPECIES, null, null, null, description,
                    null, null, null);
            case ADULT -> new AdultStage(name, SPECIES, null, null, null, description,
                    null, List.of(), null, null);
            default -> throw new IllegalArgumentException(kind.name());
        };
    }
}
