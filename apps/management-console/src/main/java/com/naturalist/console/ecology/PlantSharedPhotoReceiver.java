package com.naturalist.console.ecology;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ecology.journal.SharedPhotoReceiver;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Observer;
import com.naturalist.photos.PhotoId;
import com.naturalist.plants.PlantCommand;
import com.naturalist.plants.PlantRankName;
import com.naturalist.plants.PlantsDomain;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Objects;

/**
 * The plants domain's {@link SharedPhotoReceiver}: the bridge from an approved journal photo to
 * {@link PlantCommand.PhotoCommand#share}, so plants never reads ecology. It turns the share's {@link EntityRef} into the
 * {@link PlantRankName} it carries and refuses, counted, a reference from another domain or one naming no plants rank;
 * the command checks the rest and writes.
 */
@Component
class PlantSharedPhotoReceiver implements SharedPhotoReceiver {

    private static final Observer observer = Observer.forClass(PlantSharedPhotoReceiver.class);
    private static final PlantsDomain PLANTS = new PlantsDomain();

    private final PlantCommand plantCommand;

    PlantSharedPhotoReceiver(PlantCommand plantCommand) {
        this.plantCommand = Objects.requireNonNull(plantCommand, "plantCommand");
    }

    @Override
    public DomainId domain() {
        return PLANTS;
    }

    @Override
    public void share(EntityRef subject, PhotoId photo, NaturalistName naturalist, Instant observedOn) {
        observer.arguments("share", i -> i
                .valueObject(subject, "subject")
                .isTrue(isPlants(subject), "plantDomain")
                .isTrue(namesPlantRank(subject), "plantRankName")
                .entityId(photo, "photo")
                .entityName(naturalist, "naturalist")
                .notNull(observedOn, "observedOn"))
                .throwWhenInvalid();
        plantCommand.photos().share((PlantRankName) subject.name(), photo, naturalist, observedOn);
    }

    /** Whether {@code subject} belongs to plants; a null subject or domain does not. */
    private static boolean isPlants(EntityRef subject) {
        return subject != null && subject.domain() != null && PLANTS.value().equals(subject.domain().value());
    }

    /** Whether {@code subject} names a plants rank; a null subject or name does not. */
    private static boolean namesPlantRank(EntityRef subject) {
        return subject != null && subject.name() instanceof PlantRankName;
    }
}
