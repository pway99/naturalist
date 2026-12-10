package com.naturalist.authority.eol.hierarchy;

import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.observability.Observer;

import java.util.List;

/** Slices an already-filtered, already-sorted list into one {@link Page}, honouring the request's lookahead. */
public final class EolMockPaging {

    private static final Observer observer = Observer.forClass(EolMockPaging.class);

    private EolMockPaging() {
    }

    public static <T> Page<T> pageOf(List<T> sorted, PageRequest request) {
        observer.arguments("pageOf", i -> i
                .notNull(sorted, "sorted")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        int total = sorted.size();
        int pageSize = request.pageSize();
        int start = Math.min(request.offset(), total);
        int end = Math.min(start + pageSize, total);
        int remaining = total - end;
        int pagesAheadKnown = request.lookahead() == 0
                ? 0
                : Math.min((remaining + pageSize - 1) / pageSize, request.lookahead());
        boolean moreBeyondLookahead = remaining > request.lookahead() * pageSize;
        return new Page<>(sorted.subList(start, end), request.pageNumber(), pageSize,
                pagesAheadKnown, moreBeyondLookahead);
    }
}
