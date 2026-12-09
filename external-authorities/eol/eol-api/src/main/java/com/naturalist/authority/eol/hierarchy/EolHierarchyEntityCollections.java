package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.BehavioralCollection;

import java.util.Collection;
import java.util.List;

/**
 * Namespace for the EOL hierarchy's {@link BehavioralCollection} return types. One file per namespace,
 * nested types for everything inside (ADR-020).
 */
public interface EolHierarchyEntityCollections {

    final class TaxonCollection extends BehavioralCollection<EolTaxon> {

        TaxonCollection(Collection<EolTaxon> items) {
            super(items);
        }

        public static TaxonCollection of(Collection<EolTaxon> items) {
            return new TaxonCollection(items);
        }

        public static TaxonCollection empty() {
            return new TaxonCollection(List.of());
        }
    }

    final class SynonymCollection extends BehavioralCollection<EolSynonym> {

        SynonymCollection(Collection<EolSynonym> items) {
            super(items);
        }

        public static SynonymCollection of(Collection<EolSynonym> items) {
            return new SynonymCollection(items);
        }

        public static SynonymCollection empty() {
            return new SynonymCollection(List.of());
        }
    }

    final class ReleaseCollection extends BehavioralCollection<EolHierarchyRelease> {

        ReleaseCollection(Collection<EolHierarchyRelease> items) {
            super(items);
        }

        public static ReleaseCollection of(Collection<EolHierarchyRelease> items) {
            return new ReleaseCollection(items);
        }

        public static ReleaseCollection empty() {
            return new ReleaseCollection(List.of());
        }
    }

    final class NameMatchCollection extends BehavioralCollection<EolNameMatch> {

        NameMatchCollection(Collection<EolNameMatch> items) {
            super(items);
        }

        public static NameMatchCollection of(Collection<EolNameMatch> items) {
            return new NameMatchCollection(items);
        }

        public static NameMatchCollection empty() {
            return new NameMatchCollection(List.of());
        }
    }
}
