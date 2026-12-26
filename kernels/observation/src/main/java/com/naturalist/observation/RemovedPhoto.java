package com.naturalist.observation;

import com.naturalist.ddd.Aggregate;
import com.naturalist.ddd.EntityId;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.RankName;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * A photo an organism domain takes off one rank's page because it shows another organism: the {@link OrganismImage}s
 * of that rank that reference it, and the {@code observations} they sat under that no other image references, removed
 * as one unit, the images first. Unlike a {@link WithdrawnPhoto} it asks for no naturalist and no observation, so a
 * catalogue image is removed too. The photo itself stays stored where it is.
 *
 * <p>The images are of one photo on one rank ({@code imagesOfOnePhoto}), and every observation removed is one a
 * removed image sat under ({@code observationsUnderImages}); both checks hold vacuously when a part is missing, which
 * the part's own check reports.
 */
public record RemovedPhoto<IMG_ID extends EntityId, OBS_ID extends EntityId, R extends RankName>(
        List<OrganismImage<IMG_ID, OBS_ID, R>> images,
        Set<OBS_ID> observations
) implements Aggregate {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notEmpty(images, "images")
                .observableCollection(images, "images")
                .identifierSet(observations, "observations")
                .isTrue(imagesOfOnePhoto(), "imagesOfOnePhoto")
                .isTrue(observationsUnderImages(), "observationsUnderImages");
    }

    private boolean imagesOfOnePhoto() {
        return images == null
                || distinct(OrganismImage::photo) <= 1 && distinct(OrganismImage::parentName) <= 1;
    }

    /** How many different values the images have for {@code part}, those without one left out. */
    private long distinct(Function<OrganismImage<IMG_ID, OBS_ID, R>, ?> part) {
        return images.stream()
                .filter(Objects::nonNull)
                .map(part)
                .filter(Objects::nonNull)
                .distinct()
                .count();
    }

    private boolean observationsUnderImages() {
        if (images == null || observations == null) {
            return true;
        }
        Set<OBS_ID> underImages = images.stream()
                .filter(Objects::nonNull)
                .map(OrganismImage::observationId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return underImages.containsAll(observations);
    }
}
