package com.naturalist.catalog;

import com.naturalist.authority.eol.EolPageId;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Which catalogued organism stands on an EOL page, answered by each organism domain for its own. The caller holds the time
 * limit and the circuit breaker the call runs in, which may be around several calls at once: an implementation has none.
 */
public interface OrganismPages {

    DomainId domain();

    /** The catalogued species named by slug, when it has an EOL page. */
    Optional<CataloguedOrganism> species(String slug);

    /** The catalogued organism, of any rank, on each page; a page with none is absent. A fixed number of reads. */
    Map<EolPageId, CataloguedOrganism> onPages(Set<EolPageId> pages);
}
