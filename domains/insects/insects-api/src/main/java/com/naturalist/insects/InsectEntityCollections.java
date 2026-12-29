package com.naturalist.insects;

import com.naturalist.ddd.BehavioralCollection;
import com.naturalist.ddd.BehavioralMap;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.Set;
import java.util.Objects;
import java.util.LinkedHashSet;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;

import static com.naturalist.observability.Rules.only;

/**
 * Namespace for the insects bounded context's {@link BehavioralCollection} return types.
 *
 * <p>Nested collections scope to a single entity each:
 * <ul>
 *   <li>{@link SpeciesCollection} — multi-result return type for {@link InsectSpeciesInfo}.</li>
 *   <li>{@link ImageCollection} — multi-result return type for {@link OrganismImage}.</li>
 *   <li>{@link FamilyCollection} — multi-result return type for {@link InsectFamilyInfo}.</li>
 *   <li>{@link GenusCollection} — multi-result return type for {@link InsectGenusInfo}.</li>
 *   <li>{@link ObservationCollection} — multi-result return type for
 *       {@link OrganismObservation}.</li>
 *   <li>{@link FunctionalRoleCollection} — multi-result return type for
 *       {@link InsectFunctionalRole}.</li>
 *   <li>{@link OrderCollection} — multi-result return type for {@link InsectOrderInfo}.</li>
 *   <li>{@link AssignedFeatureCollection} — the {@link InsectFeature}s assigned to each of some ranks.</li>
 * </ul>
 *
 * <p>{@code InsectEntityCollections} is a pure container — it holds no behavior of its own,
 * mirroring the {@link InsectQuery} pattern: one file per namespace, nested types for
 * everything inside.
 */
public interface InsectEntityCollections {

    final class SpeciesCollection extends BehavioralCollection<InsectSpeciesInfo> {

        SpeciesCollection(Collection<InsectSpeciesInfo> species) {
            super(species);
        }

        public static SpeciesCollection of(Collection<InsectSpeciesInfo> species) {
            return new SpeciesCollection(species);
        }

        public static SpeciesCollection empty() {
            return new SpeciesCollection(List.of());
        }
    }

    final class ImageCollection extends BehavioralCollection<OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> {

        ImageCollection(Collection<OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> images) {
            super(images);
        }

        public static ImageCollection of(Collection<OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> images) {
            return new ImageCollection(images);
        }

        public static ImageCollection empty() {
            return new ImageCollection(List.of());
        }
    }

    final class ObservationCollection extends BehavioralCollection<OrganismObservation<InsectObservationId, InsectRankName>> {

        ObservationCollection(Collection<OrganismObservation<InsectObservationId, InsectRankName>> observations) {
            super(observations);
        }

        public static ObservationCollection of(Collection<OrganismObservation<InsectObservationId, InsectRankName>> observations) {
            return new ObservationCollection(observations);
        }

        public static ObservationCollection empty() {
            return new ObservationCollection(List.of());
        }
    }

    final class ImageGallery extends BehavioralMap<InsectRankName, OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> {

        private static final Observer observer = Observer.forClass(ImageGallery.class);

        ImageGallery(Collection<OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> images) {
            super(images, OrganismImage::parentName);
        }

        ImageGallery(Map<InsectRankName, ? extends Collection<OrganismImage<InsectImageId, InsectObservationId, InsectRankName>>> groups) {
            super(groups);
        }

        /**
         * Construct a gallery that auto-groups images by their {@link OrganismImage#parentName()}.
         * Use when the card entity matches the image parent rank (e.g. species cards).
         */
        public static ImageGallery of(Collection<OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> images) {
            // An image without a valid parent cannot be grouped, so it is counted here and left out; one wrong
            // elsewhere keeps its place, for the reader to judge.
            return new ImageGallery(observer.validArguments("of", images, "images", Level.WARN, (i, image) -> i
                    .namedEntity(image, "image", only(OrganismImage::parentName)))
                    .toList());
        }

        /**
         * Construct a gallery from a pre-computed grouping where the key is the card entity
         * name. Use when the card entity is a higher rank than the image parent (e.g. order
         * cards showing descendant species images).
         */
        public static ImageGallery grouped(Map<InsectRankName, ? extends Collection<OrganismImage<InsectImageId, InsectObservationId, InsectRankName>>> groups) {
            return new ImageGallery(groups);
        }

        public static ImageGallery empty() {
            return new ImageGallery(List.of());
        }

        /**
         * Returns the images grouped under the given entity name, or an empty
         * {@link ImageCollection} if no images exist for that entity, or the name is
         * invalid, which is counted at WARN.
         */
        public ImageCollection forEntity(InsectRankName name) {
            return observer.arguments("forEntity", i -> i
                    .identifier(name, "name"))
                    .observe(Level.WARN)
                    .whenValid(() -> ImageCollection.of(elementsForKey(name)))
                    .otherwise(ImageCollection::empty);
        }
    }

    final class FamilyCollection extends BehavioralCollection<InsectFamilyInfo> {

        FamilyCollection(Collection<InsectFamilyInfo> families) {
            super(families);
        }

        public static FamilyCollection of(Collection<InsectFamilyInfo> families) {
            return new FamilyCollection(families);
        }

        public static FamilyCollection empty() {
            return new FamilyCollection(List.of());
        }
    }

    final class GenusCollection extends BehavioralCollection<InsectGenusInfo> {

        GenusCollection(Collection<InsectGenusInfo> genera) {
            super(genera);
        }

        public static GenusCollection of(Collection<InsectGenusInfo> genera) {
            return new GenusCollection(genera);
        }

        public static GenusCollection empty() {
            return new GenusCollection(List.of());
        }
    }

    final class FunctionalRoleCollection extends BehavioralCollection<InsectFunctionalRole> {

        FunctionalRoleCollection(Collection<InsectFunctionalRole> roles) {
            super(roles);
        }

        public static FunctionalRoleCollection of(Collection<InsectFunctionalRole> roles) {
            return new FunctionalRoleCollection(roles);
        }

        public static FunctionalRoleCollection empty() {
            return new FunctionalRoleCollection(List.of());
        }

        /** A new collection ordered by the parent rank's slug. */
        public FunctionalRoleCollection sortedByParentName() {
            return new FunctionalRoleCollection(stream()
                    .sorted(Comparator.comparing(InsectFunctionalRole::parentName,
                            Comparator.nullsLast(Comparator.comparing(InsectRankName::value,
                                    Comparator.nullsLast(Comparator.naturalOrder())))))
                    .toList());
        }
    }

    final class OrderCollection extends BehavioralCollection<InsectOrderInfo> {

        OrderCollection(Collection<InsectOrderInfo> orders) {
            super(orders);
        }

        public static OrderCollection of(Collection<InsectOrderInfo> orders) {
            return new OrderCollection(orders);
        }

        public static OrderCollection empty() {
            return new OrderCollection(List.of());
        }
    }

    /**
     * The features assigned to each of some ranks itself, none inherited, ordinal-ordered within a rank. A feature is
     * assigned to a rank once, so a writer asks it what is left to assign.
     */
    final class AssignedFeatureCollection extends BehavioralMap<InsectRankName, InsectFeature> {

        private static final Observer observer = Observer.forClass(AssignedFeatureCollection.class);

        AssignedFeatureCollection(Map<InsectRankName, ? extends Collection<InsectFeature>> byRank) {
            super(byRank);
        }

        public static AssignedFeatureCollection of(Map<InsectRankName, ? extends Collection<InsectFeature>> byRank) {
            return new AssignedFeatureCollection(byRank);
        }

        public static AssignedFeatureCollection empty() {
            return new AssignedFeatureCollection(Map.of());
        }

        /** The features assigned to {@code rank} itself, ordinal-ordered; none when it carries no assignment. */
        private List<InsectFeature> carriedBy(InsectRankName rank) {
            return elementsForKey(rank);
        }

        /** Whether {@code feature} is assigned to {@code rank} itself. */
        public boolean carries(InsectRankName rank, InsectFeatureId feature) {
            observer.arguments("carries", i -> i
                    .identifier(rank, "rank")
                    .entityId(feature, "feature"))
                    .throwWhenInvalid();
            return carriedBy(rank).stream().anyMatch(carried -> feature.equals(carried.id()));
        }

        /**
         * The {@code proposed} values left to assign to {@code rank}, as the catalogue keeps them (trimmed and
         * lowercased) and in order: blanks, repeats and the values the rank already carries are dropped.
         */
        public List<String> toAssign(InsectRankName rank, Collection<String> proposed) {
            observer.arguments("toAssign", i -> i
                    .identifier(rank, "rank")
                    .notNull(proposed, "proposed"))
                    .throwWhenInvalid();
            Set<String> carried = carriedBy(rank).stream()
                    .map(InsectFeature::value)
                    .filter(Objects::nonNull)
                    .map(AssignedFeatureCollection::kept)
                    .collect(Collectors.toSet());
            Set<String> values = new LinkedHashSet<String>();
            for (String value : proposed) {
                if (value != null && !value.isBlank() && !carried.contains(kept(value))) {
                    values.add(kept(value));
                }
            }
            return List.copyOf(values);
        }

        private static String kept(String value) {
            return value.trim().toLowerCase();
        }
    }
}
