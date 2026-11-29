package com.naturalist.catalog;

import com.naturalist.observability.Metric;
import com.naturalist.observability.Observer;

import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * The catalog's growth signal: a search that found nothing, counted on {@link #METER} and
 * tagged with what was asked. Aggregated over time,
 * the queries that most often miss point at the entities most worth adding
 * ({@code topk(20, increase(naturalist_catalog_search_miss_total[30d]))}).
 * <p>
 * A miss is product signal, not an invariant to alert on, so it has its own meter rather than
 * {@code naturalist.invariant.check}; the adapters' untagged {@code search.resolved} check stays
 * as the overall miss rate.
 * <p>
 * The query is visitor text on a public site, so the {@code query} tag is bounded twice:
 * <ul>
 *   <li><b>Shape.</b> After trimming and lowercasing, a query keeps its own tag only when it
 *       is made of ASCII letters, digits, spaces and hyphens, is at most 40 characters long and
 *       holds at most 3 digits ("4-spotted" passes, a phone number does not). Anything else is
 *       tagged {@value #UNSHAPED}, which keeps email addresses, URLs and odd bytes out of the
 *       label.</li>
 *   <li><b>Cardinality.</b> At most 256 distinct shaped queries are admitted per instance; a
 *       later new one is tagged {@value #OVERFLOW}. This is a plain admitted set, not an LRU:
 *       evicting a meter that has already been scraped is what Micrometer handles badly. Each
 *       catalog holds one instance, so the set clears when the process restarts.</li>
 * </ul>
 * Design: {@code docs/plans/2026-11-29-search-miss-counter-design.md} (PL-22).
 */
public final class SearchMisses {

    /**
     * The meter every miss increments, the memo's {@code naturalist.catalog.search_miss} in
     * Micrometer's dotted form ({@link Metric} folds an underscore into a dot). Prometheus
     * exports it as {@code naturalist_catalog_search_miss_total}.
     */
    public static final String METER = "naturalist.catalog.search.miss";

    /** The tag of a query that is not shaped like a name. */
    public static final String UNSHAPED = "__unshaped__";

    /** The tag of a new shaped query once {@link #CAPACITY} distinct ones have been admitted. */
    public static final String OVERFLOW = "__overflow__";

    static final int CAPACITY = 256;
    private static final int MAX_DIGITS = 3;
    private static final Pattern NAME_SHAPE = Pattern.compile("[a-z0-9 -]{1,40}");

    private static final Observer observer = Observer.forClass(SearchMisses.class);

    private final Set<String> admitted = ConcurrentHashMap.newKeySet();

    /**
     * Counts one search that found nothing. Both catalogs pass a non-blank query; a null one
     * is a violated argument and throws.
     *
     * @param query the search text as the visitor typed it; trimmed and lowercased here
     */
    public void count(String query) {
        observer.arguments("count", i -> i.notNull(query, "query")).throwWhenInvalid();
        Metric.counter(METER).tag("query", tagFor(query.trim().toLowerCase(Locale.ROOT))).incrementCounter();
    }

    private String tagFor(String normalized) {
        if (!NAME_SHAPE.matcher(normalized).matches() || digits(normalized) > MAX_DIGITS) {
            return UNSHAPED;
        }
        return admit(normalized);
    }

    private String admit(String shaped) {
        if (admitted.contains(shaped)) {
            return shaped;
        }
        synchronized (admitted) {
            if (admitted.contains(shaped) || admitted.size() < CAPACITY) {
                admitted.add(shaped);
                return shaped;
            }
        }
        return OVERFLOW;
    }

    private static long digits(String text) {
        return text.chars().filter(c -> c >= '0' && c <= '9').count();
    }
}
