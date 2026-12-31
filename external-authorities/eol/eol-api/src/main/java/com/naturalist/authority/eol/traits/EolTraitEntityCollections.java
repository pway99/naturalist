package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.BehavioralCollection;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Namespace for EOL TraitBank's {@link BehavioralCollection} return types. One file per namespace, nested types for
 * everything inside (ADR-020).
 */
public interface EolTraitEntityCollections {

    final class TraitCollection extends BehavioralCollection<EolTrait> {

        private static final Observer observer = Observer.forClass(TraitCollection.class);

        TraitCollection(Collection<EolTrait> items) {
            super(items);
        }

        public static TraitCollection of(Collection<EolTrait> items) {
            return new TraitCollection(items);
        }

        public static TraitCollection empty() {
            return new TraitCollection(List.of());
        }

        /** The records of the page, in this collection's order; empty when this collection holds none for it. */
        public List<EolTrait> forPage(EolPageId page) {
            if (observer.arguments("forPage", i -> i
                    .namedValue(page, "page"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return List.of();
            }
            return stream().filter(trait -> Objects.equals(trait.page(), page)).toList();
        }
    }

    final class InheritedTraitCollection extends BehavioralCollection<EolInheritedTrait> {

        private static final Observer observer = Observer.forClass(InheritedTraitCollection.class);

        InheritedTraitCollection(Collection<EolInheritedTrait> items) {
            super(items);
        }

        public static InheritedTraitCollection of(Collection<EolInheritedTrait> items) {
            return new InheritedTraitCollection(items);
        }

        public static InheritedTraitCollection empty() {
            return new InheritedTraitCollection(List.of());
        }

        /** The links of the page, in this collection's order; empty when this collection holds none for it. */
        public List<EolInheritedTrait> forPage(EolPageId page) {
            if (observer.arguments("forPage", i -> i
                    .namedValue(page, "page"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return List.of();
            }
            return stream().filter(link -> Objects.equals(link.page(), page)).toList();
        }
    }

    /** The facts of some pages, one view per page that has any. */
    final class PageTraitsCollection extends BehavioralCollection<EolPageTraits> {

        private static final Observer observer = Observer.forClass(PageTraitsCollection.class);

        PageTraitsCollection(Collection<EolPageTraits> items) {
            super(items);
        }

        public static PageTraitsCollection of(Collection<EolPageTraits> items) {
            return new PageTraitsCollection(items);
        }

        public static PageTraitsCollection empty() {
            return new PageTraitsCollection(List.of());
        }

        /** The facts of the page; empty when this collection holds none for it. */
        public Optional<EolPageTraits> forPage(EolPageId page) {
            if (observer.arguments("forPage", i -> i
                    .namedValue(page, "page"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return Optional.empty();
            }
            return stream().filter(traits -> Objects.equals(traits.page(), page)).findFirst();
        }
    }

    /** Who is recorded with a page, one entry per predicate and partner. */
    final class PartnerCollection extends BehavioralCollection<EolPartner> {

        PartnerCollection(Collection<EolPartner> items) {
            super(items);
        }

        public static PartnerCollection of(Collection<EolPartner> items) {
            return new PartnerCollection(items);
        }

        public static PartnerCollection empty() {
            return new PartnerCollection(List.of());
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

    final class MetadataCollection extends BehavioralCollection<EolTraitMetadata> {

        MetadataCollection(Collection<EolTraitMetadata> items) {
            super(items);
        }

        public static MetadataCollection of(Collection<EolTraitMetadata> items) {
            return new MetadataCollection(items);
        }

        public static MetadataCollection empty() {
            return new MetadataCollection(List.of());
        }
    }

    final class TraitReleaseCollection extends BehavioralCollection<EolTraitRelease> {

        TraitReleaseCollection(Collection<EolTraitRelease> items) {
            super(items);
        }

        public static TraitReleaseCollection of(Collection<EolTraitRelease> items) {
            return new TraitReleaseCollection(items);
        }

        public static TraitReleaseCollection empty() {
            return new TraitReleaseCollection(List.of());
        }
    }

    final class AttributionCollection extends BehavioralCollection<EolAttribution> {

        private static final Observer observer = Observer.forClass(AttributionCollection.class);

        AttributionCollection(Collection<EolAttribution> items) {
            super(items);
        }

        public static AttributionCollection of(Collection<EolAttribution> items) {
            return new AttributionCollection(items);
        }

        public static AttributionCollection empty() {
            return new AttributionCollection(List.of());
        }

        /** The attribution of the named record; empty when this collection holds none for it. */
        public Optional<EolAttribution> forTrait(EolTraitName trait) {
            if (observer.arguments("forTrait", i -> i
                    .entityName(trait, "trait"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return Optional.empty();
            }
            return stream().filter(attribution -> Objects.equals(attribution.trait(), trait)).findFirst();
        }
    }
}
