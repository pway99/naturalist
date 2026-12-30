package com.naturalist.vertebrates;

import java.util.Map;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observability.Level;
import com.naturalist.ddd.BehavioralMap;
import com.naturalist.ddd.BehavioralCollection;

import java.util.Collection;
import java.util.List;

/** The collections the vertebrates queries answer with (ADR-020). */
public interface VertebrateEntityCollections {

    final class OrderCollection extends BehavioralCollection<VertebrateOrder> {

        OrderCollection(Collection<VertebrateOrder> items) {
            super(items);
        }

        public static OrderCollection of(Collection<VertebrateOrder> items) {
            return new OrderCollection(items);
        }

        public static OrderCollection empty() {
            return new OrderCollection(List.of());
        }
    }

    final class FamilyCollection extends BehavioralCollection<VertebrateFamily> {

        FamilyCollection(Collection<VertebrateFamily> items) {
            super(items);
        }

        public static FamilyCollection of(Collection<VertebrateFamily> items) {
            return new FamilyCollection(items);
        }

        public static FamilyCollection empty() {
            return new FamilyCollection(List.of());
        }
    }

    final class GenusCollection extends BehavioralCollection<VertebrateGenus> {

        GenusCollection(Collection<VertebrateGenus> items) {
            super(items);
        }

        public static GenusCollection of(Collection<VertebrateGenus> items) {
            return new GenusCollection(items);
        }

        public static GenusCollection empty() {
            return new GenusCollection(List.of());
        }
    }

    final class SpeciesCollection extends BehavioralCollection<VertebrateSpecies> {

        SpeciesCollection(Collection<VertebrateSpecies> items) {
            super(items);
        }

        public static SpeciesCollection of(Collection<VertebrateSpecies> items) {
            return new SpeciesCollection(items);
        }

        public static SpeciesCollection empty() {
            return new SpeciesCollection(List.of());
        }
    }

    final class DietCollection extends VertebrateFactCollection<VertebrateDiet> {

        DietCollection(Collection<VertebrateDiet> items) {
            super(items);
        }

        public static DietCollection of(Collection<VertebrateDiet> items) {
            return new DietCollection(items);
        }

        public static DietCollection empty() {
            return new DietCollection(List.of());
        }
    }

    final class ActivityCollection extends VertebrateFactCollection<VertebrateActivity> {

        ActivityCollection(Collection<VertebrateActivity> items) {
            super(items);
        }

        public static ActivityCollection of(Collection<VertebrateActivity> items) {
            return new ActivityCollection(items);
        }

        public static ActivityCollection empty() {
            return new ActivityCollection(List.of());
        }
    }

    final class ImageCollection extends BehavioralCollection<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> {

        ImageCollection(Collection<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> items) {
            super(items);
        }

        public static ImageCollection of(Collection<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> items) {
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
    final class ImageGallery extends BehavioralMap<VertebrateRankName, OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> {

        ImageGallery(Map<VertebrateRankName, ? extends Collection<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>>> groups) {
            super(groups);
        }

        public static ImageGallery grouped(Map<VertebrateRankName, ? extends Collection<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>>> groups) {
            return new ImageGallery(groups);
        }

        public static ImageGallery empty() {
            return new ImageGallery(Map.of());
        }

        /** The photos grouped under {@code name}, empty when it has none; none for an invalid name, counted at WARN. */
        public ImageCollection forEntity(VertebrateRankName name) {
            return observer().arguments("forEntity", i -> i
                    .identifier(name, "name"))
                    .observe(Level.WARN)
                    .whenValid(() -> ImageCollection.of(elementsForKey(name)))
                    .otherwise(ImageCollection::empty);
        }
    }

    final class ObservationCollection extends BehavioralCollection<OrganismObservation<VertebrateObservationId, VertebrateRankName>> {

        ObservationCollection(Collection<OrganismObservation<VertebrateObservationId, VertebrateRankName>> items) {
            super(items);
        }

        public static ObservationCollection of(Collection<OrganismObservation<VertebrateObservationId, VertebrateRankName>> items) {
            return new ObservationCollection(items);
        }

        public static ObservationCollection empty() {
            return new ObservationCollection(List.of());
        }
    }
}
