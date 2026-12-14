package com.naturalist.ecology.journal;

import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.observability.Observer;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Builds a {@link Page} the way the other rdbms adapters do: {@code LIMIT pageSize + 1} for the immediate next
 * page, and one bounded count over the lookahead window for the pages beyond it.
 */
final class EcologyPages {

    private static final Observer observer = Observer.forClass(EcologyPages.class);

    private EcologyPages() {
    }

    /**
     * @param rows          the page's rows as {@code (limit, offset)}
     * @param countInWindow how many rows lie in a window as {@code (skip, window)}
     * @param assemble      turns the page's rows into entities, in one batched read
     */
    static <ROW, T> Page<T> page(PageRequest request,
                                 BiFunction<Integer, Integer, List<ROW>> rows,
                                 BiFunction<Integer, Integer, Integer> countInWindow,
                                 Function<List<ROW>, List<T>> assemble) {
        observer.arguments("page", i -> i
                .valueObject(request, "request")
                .notNull(rows, "rows")
                .notNull(countInWindow, "countInWindow")
                .notNull(assemble, "assemble"))
                .throwWhenInvalid();
        int pageSize = request.pageSize();
        List<ROW> fetched = rows.apply(pageSize + 1, request.offset());
        boolean immediateMore = fetched.size() > pageSize;
        List<T> content = assemble.apply(fetched.stream().limit(pageSize).toList());

        int pagesAheadKnown = 0;
        boolean moreBeyondLookahead = immediateMore;
        if (request.lookahead() > 0 && immediateMore) {
            int window = request.lookahead() * pageSize + 1;
            int beyond = countInWindow.apply(request.offset() + pageSize, window);
            pagesAheadKnown = Math.min(request.lookahead(), (beyond + pageSize - 1) / pageSize);
            moreBeyondLookahead = beyond > request.lookahead() * pageSize;
        } else if (request.lookahead() > 0) {
            moreBeyondLookahead = false;
        }
        return new Page<>(content, request.pageNumber(), pageSize, pagesAheadKnown, moreBeyondLookahead);
    }
}
