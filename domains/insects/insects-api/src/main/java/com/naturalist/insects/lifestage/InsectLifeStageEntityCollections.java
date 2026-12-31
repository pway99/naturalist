package com.naturalist.insects.lifestage;

import com.naturalist.ddd.BehavioralCollection;
import com.naturalist.fieldnotes.Description;
import com.naturalist.insects.LifeStageKind;
import com.naturalist.observability.Observer;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Namespace for the insect life stage sub-context's {@link BehavioralCollection}
 * return types. Mirrors {@code InsectEntityCollections} — one file per namespace,
 * nested types for everything inside.
 */
public interface InsectLifeStageEntityCollections {

    final class LifeStageCollection extends BehavioralCollection<LifeStage> {

        private static final Observer observer = Observer.forClass(LifeStageCollection.class);

        LifeStageCollection(Collection<LifeStage> stages) {
            super(stages);
        }

        public static LifeStageCollection of(Collection<LifeStage> stages) {
            return new LifeStageCollection(stages);
        }

        public static LifeStageCollection empty() {
            return new LifeStageCollection(List.of());
        }

        /** Stages whose kind is in {@code sequence} first, in that order; the rest after, in enum order. */
        public LifeStageCollection orderedBy(List<LifeStageKind> sequence) {
            observer.arguments("orderedBy", i -> i.notNull(sequence, "sequence")).throwWhenInvalid();
            return new LifeStageCollection(stream()
                    .sorted(Comparator.comparingInt((LifeStage stage) -> {
                        int position = sequence.indexOf(stage.kind());
                        return position >= 0 ? position : sequence.size() + stage.kind().ordinal();
                    }))
                    .toList());
        }

        /**
         * What explains the insect's chemical armour, from the stages with a chemistry role; the others are left out.
         * The first text in life order (egg, larva, pupa, adult) written for the chemistry itself, else the description
         * of the stage that acquires the compounds, else that of the first stage; empty when no stage has a role.
         */
        public Optional<Description> armourDescription() {
            List<LifeStage> inLifeOrder = stream()
                    .filter(stage -> stage.chemistryRole() != null)
                    .sorted(Comparator.comparing(LifeStage::kind))
                    .toList();
            return inLifeOrder.stream()
                    .map(stage -> stage.chemistryRole().description())
                    .filter(Objects::nonNull)
                    .findFirst()
                    .or(() -> inLifeOrder.stream()
                            .filter(stage -> stage.chemistryRole().role() == StageChemistryRole.Role.ACQUISITION)
                            .findFirst()
                            .or(() -> inLifeOrder.stream().findFirst())
                            .map(LifeStage::description));
        }
    }
}