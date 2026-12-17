package com.naturalist.console.eol;

import com.naturalist.authority.eol.EolPageId;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** One organism domain's catalogue as the EOL page backfill reads and writes it: one adapter per domain. */
interface RankPages {

    /** Each kind of rank the domain catalogues, highest first. */
    List<RankKind<?>> kinds();

    /** The rank of this domain that holds each of these pages, for those one does: one read. */
    Map<EolPageId, ?> ranksOnPages(Set<EolPageId> pages);
}
