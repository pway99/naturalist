package com.naturalist.library;

import com.naturalist.data.EntityRepository;

import java.util.List;

interface ReferenceSiteRepository extends EntityRepository<ReferenceSiteId, ReferenceSite> {

    /** Every site, by host. Input-bounded, so unpaged: the administrator keeps the list by hand. */
    List<ReferenceSite> getAll();

    /** Removes the site; an unknown id is a no-op. */
    void delete(ReferenceSiteId id);
}
