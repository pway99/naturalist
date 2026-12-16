package com.naturalist.observation;

import com.naturalist.ddd.Aggregate;
import com.naturalist.ddd.EntityId;
import com.naturalist.observability.Constraints;
import com.naturalist.photos.PhotoId;
import com.naturalist.taxonomy.RankName;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * A shared photo an organism domain takes off one rank's page, the reverse of {@link ObservedPhoto}: the
 * {@link OrganismImage}s of {@code subject} that reference {@code photo}, and the {@code observations} they sat under
 * that no other image references, removed as one unit, the images first. Nothing is copied or released: the photo
 * itself stays stored where it is.
 *
 * <p>Every image references the photo and shows the subject ({@code imagesOfThePhoto}), and every observation removed
 * is one a removed image sat under ({@code observationsUnderImages}). Each cross-entity check holds vacuously when a
 * part is missing, which the part's own check reports.
 */
public record WithdrawnPhoto<IMG_ID extends EntityId, OBS_ID extends EntityId, R extends RankName>(
        R subject,
        PhotoId photo,
        List<OrganismImage<IMG_ID, OBS_ID, R>> images,
        Set<OBS_ID> observations
) implements Aggregate {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .identifier(subject, "subject")
                .entityId(photo, "photo")
                .notEmpty(images, "images")
                .observableCollection(images, "images")
                .notNull(observations, "observations")
                .noNullElements(observations, "observations")
                .isTrue(imagesOfThePhoto(), "imagesOfThePhoto")
                .isTrue(observationsUnderImages(), "observationsUnderImages");
    }

    private boolean imagesOfThePhoto() {
        if (subject == null || photo == null || images == null) {
            return true;
        }
        return images.stream().allMatch(image -> image == null
                || (photo.equals(image.photo()) && subject.equals(image.parentName())));
    }

    private boolean observationsUnderImages() {
        if (images == null || observations == null) {
            return true;
        }
        Set<OBS_ID> under = images.stream()
                .filter(Objects::nonNull)
                .map(OrganismImage::observationId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return under.containsAll(observations);
    }
}
