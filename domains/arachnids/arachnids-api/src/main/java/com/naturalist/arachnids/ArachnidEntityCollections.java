package com.naturalist.arachnids;

import com.naturalist.ddd.BehavioralCollection;
import com.naturalist.ddd.BehavioralMap;
import com.naturalist.observability.Level;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Namespace for the arachnids top-level sub-context's {@link BehavioralCollection}
 * return types. One file per namespace, nested types for everything inside (ADR-020).
 */
public interface ArachnidEntityCollections {

    final class OrderCollection extends BehavioralCollection<ArachnidOrder> {

        OrderCollection(Collection<ArachnidOrder> items) {
            super(items);
        }

        public static OrderCollection of(Collection<ArachnidOrder> items) {
            return new OrderCollection(items);
        }

        public static OrderCollection empty() {
            return new OrderCollection(List.of());
        }
    }

    final class FamilyCollection extends BehavioralCollection<ArachnidFamily> {

        FamilyCollection(Collection<ArachnidFamily> items) {
            super(items);
        }

        public static FamilyCollection of(Collection<ArachnidFamily> items) {
            return new FamilyCollection(items);
        }

        public static FamilyCollection empty() {
            return new FamilyCollection(List.of());
        }
    }

    final class GenusCollection extends BehavioralCollection<ArachnidGenus> {

        GenusCollection(Collection<ArachnidGenus> items) {
            super(items);
        }

        public static GenusCollection of(Collection<ArachnidGenus> items) {
            return new GenusCollection(items);
        }

        public static GenusCollection empty() {
            return new GenusCollection(List.of());
        }
    }

    final class SpeciesCollection extends BehavioralCollection<ArachnidSpecies> {

        SpeciesCollection(Collection<ArachnidSpecies> items) {
            super(items);
        }

        public static SpeciesCollection of(Collection<ArachnidSpecies> items) {
            return new SpeciesCollection(items);
        }

        public static SpeciesCollection empty() {
            return new SpeciesCollection(List.of());
        }
    }

    final class ImageCollection extends BehavioralCollection<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> {

        ImageCollection(Collection<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> items) {
            super(items);
        }

        public static ImageCollection of(Collection<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> items) {
            return new ImageCollection(items);
        }

        public static ImageCollection empty() {
            return new ImageCollection(List.of());
        }
    }

    /**
     * Photos grouped under the rank whose card shows them, which may be an ancestor of the rank
     * each photo is attached to (an order card showing its species' photos).
     */
    final class ImageGallery extends BehavioralMap<ArachnidRankName, OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> {

        ImageGallery(Map<ArachnidRankName, ? extends Collection<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>>> groups) {
            super(groups);
        }

        public static ImageGallery grouped(Map<ArachnidRankName, ? extends Collection<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>>> groups) {
            return new ImageGallery(groups);
        }

        public static ImageGallery empty() {
            return new ImageGallery(Map.of());
        }

        /** The photos grouped under {@code name}, empty when it has none; none for an invalid name, counted at WARN. */
        public ImageCollection forEntity(ArachnidRankName name) {
            return observer().arguments("forEntity", i -> i
                    .identifier(name, "name"))
                    .observe(Level.WARN)
                    .whenValid(() -> ImageCollection.of(elementsForKey(name)))
                    .otherwise(ImageCollection::empty);
        }
    }

    final class ObservationCollection extends BehavioralCollection<OrganismObservation<ArachnidObservationId, ArachnidRankName>> {

        ObservationCollection(Collection<OrganismObservation<ArachnidObservationId, ArachnidRankName>> items) {
            super(items);
        }

        public static ObservationCollection of(Collection<OrganismObservation<ArachnidObservationId, ArachnidRankName>> items) {
            return new ObservationCollection(items);
        }

        public static ObservationCollection empty() {
            return new ObservationCollection(List.of());
        }
    }
}
