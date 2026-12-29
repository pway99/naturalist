package com.naturalist.console.metrics;

import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observability.metrics.MetricsAnswer;
import com.naturalist.observability.metrics.MetricsCriteria;
import com.naturalist.observability.metrics.MetricsSource;
import com.naturalist.observability.metrics.Source;
import com.naturalist.observability.metrics.Window;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Turns the metrics page's request parameters into a validated {@link MetricsCriteria} and asks
 * it of the {@link MetricsSource}.
 *
 * <p>Nothing the browser sends reaches the metrics store unchecked: {@code source}, {@code window} and
 * {@code by} must name an enum constant or one of the source's tags, and every other parameter
 * is a filter whose tag must be one of the source's and whose value must be one the store
 * holds. A parameter that fails is dropped (or replaced by the default) with a message, never
 * an error page; each such decision is observed. For a viewer who is not an admin, the admin
 * console's own traffic ({@link AdminOnlyMetrics}) is left out of every question, filter values
 * included, so a filter naming it finds nothing.
 */
@Component
public class MetricsExplorer {

    /**
     * Request parameters that are not filters. {@code continue} is Spring Security's marker for
     * the saved request it sends you back to after signing in ({@code /metrics?continue}).
     */
    public static final Set<String> RESERVED = Set.of("source", "by", "window", "continue");

    private static final Observer observer = Observer.forClass(MetricsExplorer.class);

    private final MetricsSource metrics;
    private final Clock clock;

    MetricsExplorer(MetricsSource metrics, Clock clock) {
        this.metrics = metrics;
        this.clock = clock;
    }

    /**
     * The page's question from its parameters, asked of the store.
     *
     * @param admin whether the viewer holds {@code ROLE_ADMIN}; when not, admin traffic is hidden.
     *              A missing value is observed and taken as not admin, the side that hides
     */
    public ExplorerView explore(Map<String, String> params, Boolean admin) {
        MethodObserver methodObserver = observer.forMethod("explore");
        Map<String, String> given = methodObserver.arguments(i -> i.notNull(params, "params"))
                .observe(Level.WARN).isNotValid() ? Map.of() : params;
        boolean adminKnown = !methodObserver.arguments(i -> i.notNull(admin, "admin"))
                .observe(Level.WARN).isNotValid();
        boolean showAdmin = adminKnown && admin;
        List<String> messages = new ArrayList<>();

        Source source = choose(given.get("source"), Source.parse(given.get("source")), Source.OBSERVATIONS,
                "sourceKnown", "Unknown source \"%s\"; showing observations", messages);
        Window window = choose(given.get("window"), Window.parse(given.get("window")), Window.H24,
                "windowKnown", "Unknown window \"%s\"; showing 24h", messages);
        String requestedBy = given.get("by");
        Optional<String> by = Optional.ofNullable(requestedBy).filter(source.tags()::contains);
        MetricsCriteria asked = MetricsCriteria.of(source, window).by(choose(requestedBy, by, source.defaultBy(),
                "byKnown", "\"%s\" is not a tag of " + source.key() + "; grouping by " + source.defaultBy(), messages));
        MetricsCriteria criteria = showAdmin ? asked : AdminOnlyMetrics.hide(asked);

        for (Map.Entry<String, String> param : given.entrySet()) {
            if (RESERVED.contains(param.getKey())) {
                continue;
            }
            criteria = filtered(criteria, param.getKey(), param.getValue(), messages);
        }

        Instant end = clock.instant();
        Instant start = end.minus(window.length());
        return new ExplorerView(criteria,
                metrics.ranking(criteria),
                metrics.timeline(criteria, end),
                metrics.series(criteria),
                start,
                List.copyOf(messages));
    }

    private MetricsCriteria filtered(MetricsCriteria criteria, String tag, String value, List<String> messages) {
        MethodObserver methodObserver = observer.forMethod("filtered");
        boolean tagKnown = criteria.source().tags().contains(tag);
        methodObserver.state(s -> s.isTrue(tagKnown, "tagKnown")).observe(Level.INFO);
        if (!tagKnown) {
            messages.add("\"%s\" is not a tag of %s".formatted(tag, criteria.source().key()));
            return criteria;
        }
        boolean vocabulary = SeverityFilter.isChoice(criteria.source(), tag, value);
        if (vocabulary) {
            // A severity from the page's own vocabulary is not asked of the store.
            return criteria.with(tag, value);
        }
        MetricsAnswer<String> known = metrics.tagValues(criteria, tag);
        // An invalid answer is treated as unanswered: the filter is used unverified, as when
        // the store is down, since the store's adapter escapes the value either way.
        boolean verifiable = !methodObserver.state(s -> s.valueObject(known, "tagValues"))
                .observe(Level.WARN).isNotValid() && known.isAnswered();
        boolean valueKnown = !verifiable || known.rows().contains(value);
        methodObserver.state(s -> s.isTrue(valueKnown, "filterValueKnown")).observe(Level.INFO);
        if (!valueKnown) {
            messages.add("No %s \"%s\" in Prometheus".formatted(tag, value));
            return criteria;
        }
        return criteria.with(tag, value);
    }

    private static <T> T choose(String requested, Optional<T> parsed, T fallback,
                                String name, String message, List<String> messages) {
        boolean usable = requested == null || parsed.isPresent();
        observer.state("choose", s -> s.isTrue(usable, name)).observe(Level.INFO);
        if (!usable) {
            messages.add(message.formatted(requested));
        }
        return parsed.orElse(fallback);
    }
}
