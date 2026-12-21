package com.naturalist.data;

import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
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
     * The page with only the rows {@code keep} answers true for, and the read's own paging (number, size, what lies
     * ahead), so the page links stay as they were. The caller checks the page it read, and filters its rows with its
     * own {@code validState}, so a bad page or row is counted under the list method that showed it (B1, J4):
     *
     * <pre>{@code
     * Page<PlantOrder> read = plantQuery.orders().findPage(request);
     * Page<PlantOrder> orders = methodObserver.state(s -> s.valueObject(read, "orderPage"))
     *         .observe(Level.WARN)
     *         .whenValid(() -> Pages.validRows(read,
     *                 methodObserver.validState(Level.WARN, (s, row) -> s.namedEntity(row, "order"))))
     *         .otherwise(() -> Pages.empty(request));
     * }</pre>
     *
     * A page the caller did not check, and fails its invariants here, is refused under {@code Pages.validRows}.
     */
    public static <T> Page<T> validRows(Page<T> page, Predicate<T> keep) {
        observer.arguments("validRows", i -> i
                .valueObject(page, "page")
                .notNull(keep, "keep"))
                .throwWhenInvalid();
        List<T> valid = page.content().stream()
                .filter(keep)
                .toList();
        return new Page<>(valid, page.pageNumber(), page.pageSize(), page.pagesAheadKnown(),
                page.moreBeyondLookahead());
    }

    /** No rows, at the position {@code request} asked for: what a list shows for a page it could not read. */
    public static <T> Page<T> empty(PageRequest request) {
        observer.arguments("empty", i -> i.valueObject(request, "request")).throwWhenInvalid();
        return new Page<>(List.of(), request.pageNumber(), request.pageSize(), 0, false);
    }
}
