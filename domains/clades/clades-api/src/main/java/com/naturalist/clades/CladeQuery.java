package com.naturalist.clades;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeEntityCollections.InfoCollection;
import com.naturalist.clades.CladeEntityCollections.ReferenceCollection;
import com.naturalist.data.EntityQuery;

import java.util.Optional;
import java.util.Set;

/**
 * Namespace query for the clades domain. {@link #getByName} and {@link #touchingEolNodes} return whole {@link Clade}
 * aggregates; the nested queries read each entity alone:
 * <ul>
 *   <li>{@link InfoQuery} — {@link CladeInfo} entities.</li>
 *   <li>{@link ReferenceQuery} — {@link CladeReference} entities.</li>
 * </ul>
 *
 * <p><b>Usage:</b>
 * <pre>{@code
 * cladeQuery.getByName(CladeName.of("fabids"));     // the clade with its references
 * cladeQuery.touchingEolNodes(lineageNodes);        // the clades to overlay on one EOL lineage
 * cladeQuery.infos().findPage(request);             // clades alone, a page at a time
 * }</pre>
 */
public interface CladeQuery {

    InfoQuery infos();

    ReferenceQuery references();

    /** The clade named {@code name} with its references, or empty. */
    Optional<Clade> getByName(CladeName name);

    /**
     * The clades whose placement names any of {@code nodes} (see {@link CladeInfo.Placement#nodes()}), with their
     * references: what a trail built from an EOL lineage overlays. Empty for an empty set.
     */
    CladeCollection touchingEolNodes(Set<EolPageId> nodes);

    interface InfoQuery extends EntityQuery<CladeName, CladeInfo, InfoCollection> {

        /** The clades whose placement names any of {@code nodes}, without their references. Empty for an empty set. */
        InfoCollection touchingEolNodes(Set<EolPageId> nodes);
    }

    interface ReferenceQuery extends EntityQuery<CladeReferenceId, CladeReference, ReferenceCollection> {

        /** Every reference of any of {@code clades}, in one read. */
        ReferenceCollection forCladeNames(Set<CladeName> clades);
    }
}
