package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.InheritedTraitCollection;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.PartnerCollection;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.TraitCollection;
import com.naturalist.data.EntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

class EolTraitRepository {

    protected interface TraitRepository extends EntityRepository<EolTraitName, EolTrait> {

        /** The page's own records, counted per predicate; empty for a page with none. */
        Map<EolTermUri, Integer> getPredicateCounts(EolPageId page);

        /**
         * Up to {@code perPredicate} of the page's own records of each predicate, by predicate URI and then trait
         * name; {@code perPredicate} is at least 1.
         */
        List<EolTrait> getFirstPerPredicate(EolPageId page, Integer perPredicate);

        /** The page's own records of one predicate, by trait name. */
        Page<EolTrait> getByPageAndPredicate(EolPageId page, EolTermUri predicate, PageRequest request);

        /**
         * Batched sibling of {@link #getPredicateCounts}: each requested page maps to its counts, empty for a page with
         * none.
         */
        Map<EolPageId, Map<EolTermUri, Integer>> getPredicateCountsByPages(Set<EolPageId> pages);

        /**
         * Batched sibling of {@link #getFirstPerPredicate}: the records of every requested page, by page, then
         * predicate URI, then trait name; the collection says which are a page's ({@code forPage}).
         * {@code perPredicate} is at least 1.
         */
        TraitCollection getFirstPerPredicateByPages(Set<EolPageId> pages, Integer perPredicate);

        /**
         * Who is recorded with a page: SUBJECT before OBJECT, then by predicate URI, then most records, then partner page
         * as a number; at most {@link EolTraitQuery.TraitQuery#PARTNERS_PER_PREDICATE} of each side and predicate. A
         * record of the page about itself counts once on each side. Records whose value is not a page are left out, and
         * names are compared character by character. Empty, with no select, when the search has no predicate.
         */
        PartnerCollection partners(EolPartnerSearch search);
    }

    protected interface MetadataRepository extends EntityRepository<EolMetadataName, EolTraitMetadata> {
    }

    protected interface TermRepository extends EntityRepository<EolTermName, EolTerm> {
    }

    protected interface ResourceRepository extends EntityRepository<EolResourceName, EolResource> {
    }

    protected interface InheritedTraitRepository extends EntityRepository<EolInheritedTraitName, EolInheritedTrait> {

        /** The links that apply another page's record to this page, by trait name; empty for none. */
        List<EolInheritedTrait> getByPage(EolPageId page);

        /** Batched sibling of {@link #getByPage}: the links of every requested page, by page then trait name; the collection says which are a page's. */
        InheritedTraitCollection getByPages(Set<EolPageId> pages);
    }

    protected interface ReleaseRepository extends EntityRepository<EolTraitReleaseName, EolTraitRelease> {

        /** The release with the latest {@code importedAt}; empty when none is imported. */
        Optional<EolTraitRelease> getCurrent();
    }
}
