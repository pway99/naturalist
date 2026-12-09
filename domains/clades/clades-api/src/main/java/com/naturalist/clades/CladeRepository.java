package com.naturalist.clades;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.EntityRepository;

import java.util.List;
import java.util.Set;

/**
 * Namespace for the clades domain's repositories, one per entity of the {@link Clade} aggregate (ADR-020):
 * <ul>
 *   <li>{@link InfoRepository} — {@link CladeInfo} entities.</li>
 *   <li>{@link ReferenceRepository} — {@link CladeReference} entities.</li>
 * </ul>
 * A {@code class}, so the nested contracts stay package-private ({@code protected}).
 */
class CladeRepository {
    private CladeRepository() {
    }

    protected interface InfoRepository extends EntityRepository<CladeName, CladeInfo> {

        /**
         * Every clade whose placement names any of {@code nodes}: a bookmark on one of them, or a between-rungs clade
         * whose upper boundary or any lower boundary is one of them. One read for the whole set.
         */
        List<CladeInfo> getByEolNodes(Set<EolPageId> nodes);
    }

    protected interface ReferenceRepository extends EntityRepository<CladeReferenceId, CladeReference> {

        /** Every reference of any of {@code clades}, in one read. */
        List<CladeReference> getByCladeNames(Set<CladeName> clades);

        /** Deletes the references with these ids, returning how many were deleted. */
        int delete(Set<CladeReferenceId> ids);
    }
}
