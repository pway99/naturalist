package com.naturalist.insects;

import com.naturalist.catalog.DisplayName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ReadModel;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.taxonomy.ScientificName;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Presentation read models: what a page or list card shows a particular viewer, as opposed to
 * what insects are. Assembled from the biology by {@link InsectViewQuery}; nothing in the
 * biology refers to them.
 */
public interface InsectViews {
    /**
     * What the page knows about the naturalist looking at it; {@link #anonymous()} when no one is signed in, and
     * {@link #unanswered()} when their collection could not be read, so the page shows the biology and says so.
     * Never stored: it lives only in the response.
     *
     * @param answered whether the viewer's collection was read; an unanswered viewer has collected nothing
     */
    record Viewer(Boolean collected, InsectEntityCollections.ImageCollection ownImages, Map<InsectImageId, OrganismObservation<InsectObservationId, InsectRankName>> ownObservationByImage,
                  Boolean answered) implements ValueObject {
        public Viewer {
            // Unmodifiable but insertion-ordered; null is left for the invariant to report.
            ownObservationByImage = ownObservationByImage == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(ownObservationByImage));
        }

        /** A signed-in viewer whose collection was read. */
        public static Viewer of(Boolean collected, InsectEntityCollections.ImageCollection ownImages,
                                Map<InsectImageId, OrganismObservation<InsectObservationId, InsectRankName>> ownObservationByImage) {
            return new Viewer(collected, ownImages, ownObservationByImage, true);
        }

        public static Viewer anonymous() {
            return of(false, InsectEntityCollections.ImageCollection.empty(), Map.of());
        }

        /** A signed-in viewer whose collection could not be read. */
        public static Viewer unanswered() {
            return new Viewer(false, InsectEntityCollections.ImageCollection.empty(), Map.of(), false);
        }

        /** Whether the viewer's collection was read; a missing flag reads as not answered. */
        public boolean isAnswered() {
            return Boolean.TRUE.equals(answered);
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notNull(answered, "answered")
                    .notNull(collected, "collected")
                    .behavioralCollection(ownImages, "ownImages")
                    .entries(ownObservationByImage, "ownObservationByImage",
                            (c, image) -> c.entityId(image, "image"),
                            (c, observation) -> c.namedEntity(observation, "observation"))
                    .whenNotNull(ownImages, a -> a
                            .whenNotNull(ownObservationByImage, b -> b
                                    .isTrue(keysAreOwnImages(), "observationKeysAreOwnImages")
                                    .whenNotNull(collected, c -> c
                                            .isTrue(isAnswered() || hasNothing(), "unansweredHasNothing"))));
        }

        private boolean hasNothing() {
            return !collected && ownImages.isEmpty() && ownObservationByImage.isEmpty();
        }

        private boolean keysAreOwnImages() {
            return ownObservationByImage.keySet().stream().allMatch(id -> ownImages.stream().anyMatch(image -> Objects.equals(image.id(), id)));
        }
    }

    /** One rank page as a given naturalist sees it: the biology plus what that naturalist has collected of it. */
    record RankPage(Insect insect, Viewer viewer) implements ReadModel {
        public static RankPage anonymous(Insect insect) {
            return new RankPage(insect, Viewer.anonymous());
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .readModel(insect, "insect")
                    .valueObject(viewer, "viewer");
        }
    }

    /** One species-list card: the species with the labels, role, photos and viewer state the card shows. */
    record SpeciesCard(InsectSpeciesInfo species, @Nullable InsectGenusInfo genus, @Nullable InsectFamilyInfo family,
                       @Nullable InsectFunctionalRole role, InsectEntityCollections.ImageCollection images,
                       Boolean collected) implements ReadModel {
        private static final String NO_LABEL = "\u2014";

        public String displayName() {
            return species == null ? NO_LABEL : species.displayName(genus);
        }

        public String binomial() {
            return species == null ? NO_LABEL : species.binomial(genus);
        }

        public String familyLabel() {
            if (family != null && family.family() != null) {
                return NamedValues.value(family.family());
            }
            return genus != null && genus.familyName() != null ? NamedValues.value(genus.familyName()) : NO_LABEL;
        }

        public String genusLabel() {
            if (genus != null && genus.genus() != null) {
                return NamedValues.value(genus.genus());
            }
            return species != null && species.genusName() != null ? NamedValues.value(species.genusName()) : NO_LABEL;
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .namedEntity(species, "species")
                    .behavioralCollection(images, "images")
                    .namedEntityOrNull(genus, "genus")
                    .namedEntityOrNull(family, "family")
                    .observableOrNull(role, "role")
                    .notNull(collected, "collected")
                    .when(species != null && genus != null, c -> c
                            .isTrue(species.belongsToGenus(genus.name()), "genusIsSpeciesGenus"))
                    .when(genus != null && family != null, c -> c
                            .isTrue(genus.belongsToFamily(family.name()), "familyIsGenusFamily"));
        }
    }

    /** One rank-list card (order / family / genus): names, labels and the rank's subtree gallery. */
    record RankCard(InsectRankName name, DisplayName displayName, ScientificName scientificName,
                    @Nullable InsectRankName parentName, @Nullable String parentLabel,
                    InsectEntityCollections.ImageCollection images) implements ReadModel {
        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .identifier(name, "name")
                    .namedValue(displayName, "displayName")
                    .namedValue(scientificName, "scientificName")
                    .identifierOrNull(parentName, "parentName")
                    .behavioralCollection(images, "images");
        }
    }
}
