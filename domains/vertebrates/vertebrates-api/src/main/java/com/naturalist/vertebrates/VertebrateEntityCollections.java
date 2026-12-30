package com.naturalist.vertebrates;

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
}
