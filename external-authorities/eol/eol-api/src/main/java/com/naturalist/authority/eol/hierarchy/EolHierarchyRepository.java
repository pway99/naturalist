package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.EntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

class EolHierarchyRepository {

    protected interface TaxonRepository extends EntityRepository<EolTaxonName, EolTaxon> {

        Optional<EolTaxon> getByPageId(EolPageId pageId);

        /** Batched sibling of {@link #getByPageId}; page ids with no taxon are skipped. */
        List<EolTaxon> getByPageIds(Set<EolPageId> pageIds);

        /** The taxon and every ancestor, root first; empty when the taxon is not found. */
        List<EolTaxon> getLineage(EolTaxonName name);

        /** As {@link #getLineage}, found by page id; empty when no taxon has the page id. */
        List<EolTaxon> getLineageByPageId(EolPageId pageId);

        /**
         * Batched sibling of {@link #getLineageByPageId}: each page id that has a taxon maps to its lineage, root
         * first; page ids with no taxon are absent from the map. One parent cycle refuses the whole call.
         */
        Map<EolPageId, List<EolTaxon>> getLineagesByPageIds(Set<EolPageId> pageIds);

        /** The direct children of a taxon, by canonical name and then name. */
        Page<EolTaxon> getChildren(EolTaxonName parent, PageRequest request);

        /** How many direct children a taxon has; zero for a leaf or a name no taxon has. */
        int countChildren(EolTaxonName parent);

        /**
         * Batched sibling of {@link #countChildren}, by page id, in one read: each page id that has a taxon maps to
         * its direct child count, zero for a leaf; page ids with no taxon are absent.
         */
        Map<EolPageId, Integer> countChildrenByPageIds(Set<EolPageId> parents);

        /** Taxa whose canonical name matches {@code name}; a non-null {@code rank} must also equal the taxon's. */
        List<EolTaxon> getBySearchName(EolSearchName name, @Nullable EolRank rank);

        /**
         * Batched sibling of {@link #getBySearchName}, at any rank: taxa whose canonical name matches one of
         * {@code names}. The caller filters by rank, since each name in a batch may be proposed at its own.
         */
        List<EolTaxon> getBySearchNames(Set<EolSearchName> names);

        /**
         * Batched sibling of {@link #getLineage}: each named taxon that is found maps to its lineage, root first;
         * names with no taxon are absent from the map. One parent cycle refuses the whole call.
         */
        Map<EolTaxonName, List<EolTaxon>> getLineages(Set<EolTaxonName> names);
    }

    protected interface SynonymRepository extends EntityRepository<EolSynonymName, EolSynonym> {

        /** Synonyms whose canonical name matches {@code name}; a non-null {@code rank} must also equal the synonym's. */
        List<EolSynonym> getBySearchName(EolSearchName name, @Nullable EolRank rank);

        /**
         * Batched sibling of {@link #getBySearchName}, at any rank: synonyms whose canonical name matches one of
         * {@code names}.
         */
        List<EolSynonym> getBySearchNames(Set<EolSearchName> names);

        /** The synonyms of one accepted taxon, by canonical name and then name. */
        Page<EolSynonym> getByAcceptedTaxon(EolTaxonName accepted, PageRequest request);
    }

    protected interface ReleaseRepository extends EntityRepository<EolReleaseName, EolHierarchyRelease> {

        /** The release with the latest {@code importedAt}; empty when none is imported. */
        Optional<EolHierarchyRelease> getCurrent();
    }
}
