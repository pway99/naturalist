package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolHierarchyEntityCollections.NameMatchCollection;
import com.naturalist.authority.eol.hierarchy.EolHierarchyEntityCollections.ReleaseCollection;
import com.naturalist.authority.eol.hierarchy.EolHierarchyEntityCollections.SynonymCollection;
import com.naturalist.authority.eol.hierarchy.EolHierarchyEntityCollections.TaxonCollection;
import com.naturalist.data.EntityQuery;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Namespace query for the EOL Dynamic Hierarchy: the single entry point for reading EOL's backbone taxonomy.
 *
 * <ul>
 *   <li>{@link TaxonQuery}: accepted taxa, their lineages, children and name matches.</li>
 *   <li>{@link SynonymQuery}: the names EOL treats as other names for an accepted taxon.</li>
 *   <li>{@link ReleaseQuery}: the imported releases of the hierarchy.</li>
 *   <li>{@link ReleaseStatusQuery}: the release watch's last answer on whether a newer release is published.</li>
 * </ul>
 */
public interface EolHierarchyQuery {

    TaxonQuery taxa();

    SynonymQuery synonyms();

    ReleaseQuery releases();

    ReleaseStatusQuery releaseStatus();

    interface TaxonQuery extends EntityQuery<EolTaxonName, EolTaxon, TaxonCollection> {

        /** The taxon with this EOL page id; empty when none has it. */
        Optional<EolTaxon> byPageId(EolPageId pageId);

        /** Batched sibling of {@link #byPageId}; page ids with no taxon are skipped. */
        TaxonCollection byPageIds(Set<EolPageId> pageIds);

        /** The path from Life down to the taxon with this page id, root first; empty when none has it. */
        Optional<EolLineage> lineage(EolPageId pageId);

        /**
         * Batched sibling of {@link #lineage(EolPageId)}: each page id that has a taxon maps to its lineage; page
         * ids with no taxon are skipped. One repository call, however many page ids.
         */
        Map<EolPageId, EolLineage> lineages(Set<EolPageId> pageIds);

        /** The path from Life down to the named taxon, root first; empty when it is not found. */
        Optional<EolLineage> lineage(EolTaxonName name);

        /** The direct children of a taxon, by canonical name and then name. */
        Page<EolTaxon> children(EolTaxonName parent, PageRequest request);

        /** As {@link #children(EolTaxonName, PageRequest)}, found by page id; an empty page when no taxon has it. */
        Page<EolTaxon> children(EolPageId parent, PageRequest request);

        /**
         * How many direct children each page id's taxon has, in a fixed number of reads however many page ids: each page
         * id that has a taxon maps to its direct child count; page ids with no taxon are absent.
         */
        Map<EolPageId, Integer> childCounts(Set<EolPageId> parents);

        /**
         * The accepted taxa a name reaches, directly or through a synonym, each taxon once. Accepted-name
         * matches come first (by canonical name, then name), then the taxa reached only through a synonym.
         * A non-null {@code rank} must equal the matched taxon's or synonym's rank.
         */
        NameMatchCollection matching(EolSearchName name, @Nullable EolRank rank);

        /**
         * The EOL page a name stands for: that of the one accepted taxon with a page the name reaches, by its own
         * name if any taxon with a page carries it, else through a synonym. Empty when the name reaches no taxon
         * with a page, and when it reaches more than one (a homonym, such as Morus the mulberry and Morus the
         * gannet), since the name alone cannot say which page is meant.
         */
        Optional<EolPageId> pageFor(EolSearchName name);

        /**
         * Where a proposed lineage lands in the current release. Names are tried deepest first; a name that
         * matches several taxa keeps only those whose lineage holds each higher proposed name it has a step of
         * that rank for (so "Plantae" picks the mulberry Morus and "Aves" the gannet). The first name left with
         * one taxon places the proposal, and each higher name is then found in, or disagreeing with, its lineage.
         * Reads in a fixed number of batched selects; writes nothing.
         *
         * @throws IllegalStateException when no release is imported
         */
        EolPlacement place(EolProposedLineage proposed);

        /**
         * As {@link #place(EolProposedLineage)}, for a caller that has read the current release already, to check that
         * there is one, say: the release is not read again. A caller with no use for the release itself asks
         * {@link #place(EolProposedLineage)}.
         *
         * @param release the current release, as {@link ReleaseQuery#current} answered it; any other is not detected,
         *                and the placement would name a release its taxa do not come from
         */
        EolPlacement place(EolProposedLineage proposed, EolHierarchyRelease release);

        /**
         * Batched sibling of {@link #place}: where each proposed lineage lands, each told apart by its own higher
         * names exactly as {@link #place} tells it alone. Reads in the same fixed number of batched selects however
         * many lineages are proposed; writes nothing. Empty for none. The caller reads the current release, and so knows
         * that there is one; it is not read again.
         *
         * @param release the current release, as {@link ReleaseQuery#current} answered it; any other is not detected,
         *                and the placements would name a release their taxa do not come from
         */
        Map<EolProposedLineage, EolPlacement> placeAll(Set<EolProposedLineage> proposed, EolHierarchyRelease release);
    }

    interface SynonymQuery extends EntityQuery<EolSynonymName, EolSynonym, SynonymCollection> {

        /** The synonyms of one accepted taxon, by canonical name and then name. */
        Page<EolSynonym> forTaxon(EolTaxonName taxon, PageRequest request);
    }

    interface ReleaseQuery extends EntityQuery<EolReleaseName, EolHierarchyRelease, ReleaseCollection> {

        /** The release imported last; empty when none is imported. */
        Optional<EolHierarchyRelease> current();
    }

    interface ReleaseStatusQuery {

        /** The last check's answer, or {@link EolReleaseStatus#notYetChecked} before the first; never asks Zenodo. */
        EolReleaseStatus status();
    }
}
