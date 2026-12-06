package com.naturalist.arachnids;

import com.naturalist.ddd.BehavioralCollection;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;

import java.util.Collection;
import java.util.List;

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
