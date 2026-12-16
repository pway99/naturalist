package com.naturalist.observation;

import com.naturalist.ddd.Aggregate;
import com.naturalist.ddd.EntityId;
import com.naturalist.naturalist.NaturalistName;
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
 * {@link OrganismImage}s of {@code subject} that reference {@code photo} and sit under {@code naturalist}'s own
 * observations ({@code under}), and the {@code observations} among those
 * that no other image references, removed as one unit, the images first. Nothing is copied or released: the photo
 * itself stays stored where it is.
 *
 * <p>Every image references the photo and shows the subject ({@code imagesOfThePhoto}), and every observation removed
 * is one a removed image sat under ({@code observationsUnderImages}); every image sits under an observation of the
 * naturalist, so a catalogue image or another naturalist's is never removed ({@code imagesOfTheNaturalist}). Each cross-entity check holds vacuously when a
 * part is missing, which the part's own check reports.
 */
public record WithdrawnPhoto<IMG_ID extends EntityId, OBS_ID extends EntityId, R extends RankName>(
        R subject,
        PhotoId photo,
        NaturalistName naturalist,
        List<OrganismImage<IMG_ID, OBS_ID, R>> images,
        List<OrganismObservation<OBS_ID, R>> under,
        Set<OBS_ID> observations
) implements Aggregate {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .identifier(subject, "subject")
                .entityId(photo, "photo")
                .entityName(naturalist, "naturalist")
                .notEmpty(images, "images")
                .observableCollection(images, "images")
                .notNull(under, "under")
                .noNullElements(under, "under")
                .notNull(observations, "observations")
                .noNullElements(observations, "observations")
                .isTrue(imagesOfThePhoto(), "imagesOfThePhoto")
                .isTrue(observationsUnderImages(), "observationsUnderImages")
                .isTrue(imagesOfTheNaturalist(), "imagesOfTheNaturalist");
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
        Set<OBS_ID> underImages = images.stream()
                .filter(Objects::nonNull)
                .map(OrganismImage::observationId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return underImages.containsAll(observations);
    }

    /**
     * Whether every image sits under one of {@code under}, and every one of {@code under} was observed by
     * {@code naturalist}: a withdrawal never touches a catalogue image (no observation) or another naturalist's.
     */
    private boolean imagesOfTheNaturalist() {
        if (naturalist == null || images == null || under == null) {
            return true;
        }
        Set<OBS_ID> theirs = under.stream()
                .filter(Objects::nonNull)
                .filter(observation -> naturalist.equals(observation.observedBy()))
                .map(OrganismObservation::id)
                .collect(Collectors.toSet());
        return images.stream().allMatch(image -> image == null
                || (image.observationId() != null && theirs.contains(image.observationId())));
    }
}
