package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.EntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;

import java.util.List;
import java.util.Map;
import java.util.Optional;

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
    }

    protected interface ReleaseRepository extends EntityRepository<EolTraitReleaseName, EolTraitRelease> {

        /** The release with the latest {@code importedAt}; empty when none is imported. */
        Optional<EolTraitRelease> getCurrent();
    }
}
