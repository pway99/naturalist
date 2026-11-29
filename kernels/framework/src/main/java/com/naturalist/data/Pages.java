package com.naturalist.data;

import com.naturalist.ddd.Named;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Helpers over the paged-read contract: streaming a whole catalog, and keeping a console page to its
 * valid rows.
 *
 * <p>Used by consumers that need to walk an entire catalog without loading it
 * into memory all at once: catalog assembly, bulk exports, anything whose
 * job is iteration rather than browsing. Pages are loaded lazily; each page
 * uses {@code lookahead == 0} so the adapter never pays for horizon
 * information the consumer does not consult.
 */
public final class Pages {

    private static final Observer observer = Observer.forClass(Pages.class);

    private Pages() {
    }

    /**
     * Lazy stream over every entity reachable through {@code loader}, paging
     * forward {@code pageSize} rows at a time. The first page is requested
     * eagerly to let the adapter signal failure up front; subsequent pages
     * load on demand as the stream is consumed.
     *
     * <p>Pick {@code pageSize} for the consumer, not for the adapter — a
     * catalog-assembly streamer pushing into Solr typically uses 1000;
     * a smaller throughput-bounded consumer can use less. The kernel
     * caps {@code pageSize} at {@link PageRequest#MAX_PAGE_SIZE}.
     *
     * @param pageSize rows per page
     * @param loader   page-fetch callback, typically {@code repository::getPage}
     *                 or {@code query::findPage}
     * @param <E>      the entity type
     */
    public static <E> Stream<E> stream(Integer pageSize, Function<PageRequest, Page<E>> loader) {
        MethodObserver methodObserver = observer.forMethod("stream");
        methodObserver.arguments(i -> i
                .inRange(pageSize, 1, PageRequest.MAX_PAGE_SIZE, "pageSize")
                .notNull(loader, "loader"))
                .throwWhenInvalid();
        Page<E> first = loaded(methodObserver, loader.apply(PageRequest.first(pageSize)));
        return Stream.iterate(
                first,
                Objects::nonNull,
                page -> page.hasNext()
                        ? loaded(methodObserver, loader.apply(PageRequest.of(page.pageNumber() + 1, pageSize)))
                        : null)
                .flatMap(page -> page.content().stream());
    }

    /**
     * A page the loader handed back, refused when it is missing or fails its invariants: a null page would
     * silently end the catalog early, and a null {@code content} would throw inside the stream, uncounted.
     */
    private static <E> Page<E> loaded(MethodObserver methodObserver, Page<E> page) {
        methodObserver.state(s -> s.valueObject(page, "page")).throwWhenInvalid();
        return page;
    }

    /**
     * The page with every stored row that fails its invariants counted at WARN and left out, for a list
     * page that shows what it can (B1, J4). The paging (number, size, what lies ahead) is the read's own,
     * so the page links stay as they were. A missing or invalid page is counted under {@code <kind>Page}
     * and answered as an empty page at the requested position. Each check is counted under the caller's
     * scope: pass the list method's own {@code methodObserver}. The page is the caller's acquired value, so
     * it is checked there ({@code state}); the helper's own arguments are refused under {@code Pages.validRows}.
     */
    public static <T extends Named<?>> Page<T> validRows(MethodObserver methodObserver, PageRequest request,
                                                         Page<T> page, String kind) {
        observer.arguments("validRows", i -> i
                .notNull(methodObserver, "methodObserver")
                .valueObject(request, "request")
                .notBlank(kind, "kind"))
                .throwWhenInvalid();
        if (methodObserver.state(s -> s
                .valueObject(page, kind + "Page"))
                .observe(Level.WARN)
                .isNotValid()) {
            return new Page<>(List.of(), request.pageNumber(), request.pageSize(), 0, false);
        }
        List<T> valid = page.content().stream()
                .filter(row -> !methodObserver.state(s -> s
                        .namedEntity(row, kind))
                        .observe(Level.WARN)
                        .isNotValid())
                .toList();
        return new Page<>(valid, page.pageNumber(), page.pageSize(), page.pagesAheadKnown(),
                page.moreBeyondLookahead());
    }
}
