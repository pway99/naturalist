package com.naturalist.ecology.journal;

import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.observability.Observer;

import java.util.List;

/**
 * Pages an already-ordered list the way the in-memory {@code TestEntitySource} pages by key, and the rdbms
 * adapter pages by {@code LIMIT pageSize + 1}: {@code pagesAheadKnown} is the pages that remain, up to the
 * request's lookahead, and {@code moreBeyondLookahead} says rows remain past that window. The journal pages
 * newest first, which the source's own key order cannot give.
 */
final class EcologyPaging {

    private static final Observer observer = Observer.forClass(EcologyPaging.class);

    private EcologyPaging() {
    }

    static <T> Page<T> page(List<T> ordered, PageRequest request) {
        observer.arguments("page", i -> i
                .notNull(ordered, "ordered")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        int total = ordered.size();
        int offset = request.offset();
        int pageSize = request.pageSize();
        if (offset >= total) {
            return new Page<>(List.of(), request.pageNumber(), pageSize, 0, false);
        }
        int end = Math.min(offset + pageSize, total);
        int remaining = total - end;
        int lookahead = request.lookahead();
        int pagesAheadKnown;
        boolean moreBeyondLookahead;
        if (lookahead == 0) {
            pagesAheadKnown = 0;
            moreBeyondLookahead = remaining > 0;
        } else {
            pagesAheadKnown = Math.min((remaining + pageSize - 1) / pageSize, lookahead);
            moreBeyondLookahead = remaining > lookahead * pageSize;
        }
        return new Page<>(ordered.subList(offset, end), request.pageNumber(), pageSize, pagesAheadKnown,
                moreBeyondLookahead);
    }
}
