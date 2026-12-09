package com.naturalist.authority.eol.hierarchy;

import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.observability.Observer;

import java.util.List;
import java.util.function.IntBinaryOperator;

/**
 * Builds one {@link Page} from a LIMIT n+1 read: the extra row says whether another page follows, and the
 * request's lookahead is answered by one thin count over the window past this page.
 */
public final class EolPaging {

    private static final Observer observer = Observer.forClass(EolPaging.class);

    private EolPaging() {
    }

    /**
     * @param fetched       the rows read with {@code LIMIT pageSize + 1}, already in page order
     * @param countInWindow rows in the window starting at its first argument and holding at most its second
     */
    public static <T> Page<T> pageOf(List<T> fetched, PageRequest request, IntBinaryOperator countInWindow) {
        observer.arguments("pageOf", i -> i
                .notNull(fetched, "fetched")
                .valueObject(request, "request")
                .notNull(countInWindow, "countInWindow"))
                .throwWhenInvalid();
        int pageSize = request.pageSize();
        boolean immediateMore = fetched.size() > pageSize;
        List<T> content = fetched.stream().limit(pageSize).toList();
        int pagesAheadKnown = 0;
        boolean moreBeyondLookahead = immediateMore;
        if (request.lookahead() > 0 && immediateMore) {
            int window = request.lookahead() * pageSize + 1;
            int beyond = countInWindow.applyAsInt(request.offset() + pageSize, window);
            pagesAheadKnown = Math.min(request.lookahead(), (beyond + pageSize - 1) / pageSize);
            moreBeyondLookahead = beyond > request.lookahead() * pageSize;
        } else if (request.lookahead() > 0) {
            moreBeyondLookahead = false;
        }
        return new Page<>(content, request.pageNumber(), pageSize, pagesAheadKnown, moreBeyondLookahead);
    }
}
