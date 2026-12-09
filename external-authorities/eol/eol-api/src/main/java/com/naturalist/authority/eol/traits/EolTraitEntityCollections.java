package com.naturalist.authority.eol.traits;

import com.naturalist.ddd.BehavioralCollection;

import java.util.Collection;
import java.util.List;

/**
 * Namespace for EOL TraitBank's {@link BehavioralCollection} return types. One file per namespace, nested types for
 * everything inside (ADR-020).
 */
public interface EolTraitEntityCollections {

    final class TraitCollection extends BehavioralCollection<EolTrait> {

        TraitCollection(Collection<EolTrait> items) {
            super(items);
        }

        public static TraitCollection of(Collection<EolTrait> items) {
            return new TraitCollection(items);
        }

        public static TraitCollection empty() {
            return new TraitCollection(List.of());
        }
    }

    final class TermCollection extends BehavioralCollection<EolTerm> {

        TermCollection(Collection<EolTerm> items) {
            super(items);
        }

        public static TermCollection of(Collection<EolTerm> items) {
            return new TermCollection(items);
        }

        public static TermCollection empty() {
            return new TermCollection(List.of());
        }
    }

    final class ResourceCollection extends BehavioralCollection<EolResource> {

        ResourceCollection(Collection<EolResource> items) {
            super(items);
        }

        public static ResourceCollection of(Collection<EolResource> items) {
            return new ResourceCollection(items);
        }

        public static ResourceCollection empty() {
            return new ResourceCollection(List.of());
        }
    }
}
