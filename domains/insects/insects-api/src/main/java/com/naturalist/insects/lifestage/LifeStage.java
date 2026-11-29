package com.naturalist.insects.lifestage;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.Description;
import com.naturalist.insects.InsectRankName;
import com.naturalist.insects.LifeStageKind;
import com.naturalist.insects.LifeStageName;
import org.jspecify.annotations.Nullable;

/**
 * A stage in an insect's life cycle. Sealed over four permitted subtypes.
 * Cross-stage invariants (chemistry coherence, metabolous-type consistency)
 * are enforced at the InsectSpeciesInfo aggregate root, not here.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
@JsonSubTypes({
        @JsonSubTypes.Type(value = EggStage.class, name = "EGG"),
        @JsonSubTypes.Type(value = LarvaStage.class, name = "LARVA"),
        @JsonSubTypes.Type(value = PupaStage.class, name = "PUPA"),
        @JsonSubTypes.Type(value = AdultStage.class, name = "ADULT")
})
public sealed interface LifeStage extends NamedEntity<LifeStageName>
        permits EggStage, LarvaStage, PupaStage, AdultStage {

    LifeStageKind kind();

    /**
     * The typed name of the catalogued rank (family, genus, or species) this
     * stage is attached to. Mirrors {@code OrganismImage.parentName}: the sealed
     * {@link InsectRankName} marker statically constrains the slot to insect-side
     * rank names. Jackson dispatch is declared on each permit's component, not
     * here, to keep the discriminator off direct leaf-class serialization.
     */
    InsectRankName parentName();

    StagePhenology phenology();

    StageHabitat habitat();

    @Nullable
    StageChemistryRole chemistryRole();

    Description description();

    /**
     * Whether this stage's composite name is its parent's slug plus its own kind's slug
     * ({@code battus-philenor-egg} on the egg of {@code battus-philenor}), as
     * {@link LifeStageName#of} builds it. True when the name or parent is missing, which
     * their own constraints report.
     */
    default boolean nameMatchesParentAndKind() {
        if (name() == null || NamedValues.value(name()) == null || parentName() == null || kind() == null) return true;
        return NamedValues.value(name()).equals(parentName().value() + "-" + kind().slug());
    }
}
