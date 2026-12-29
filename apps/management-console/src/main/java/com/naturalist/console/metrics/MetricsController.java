package com.naturalist.console.metrics;

import com.naturalist.console.auth.CurrentNaturalistView;
import com.naturalist.observability.Level;
import com.naturalist.observability.MeterNames;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observability.metrics.CacheReading;
import com.naturalist.observability.metrics.Gauge;
import com.naturalist.observability.metrics.MetricSample;
import com.naturalist.observability.metrics.MetricSeries;
import com.naturalist.observability.metrics.MetricsAnswer;
import com.naturalist.observability.metrics.MetricsCriteria;
import com.naturalist.observability.metrics.MetricsSource;
import com.naturalist.observability.metrics.Source;
import com.naturalist.observability.metrics.Window;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Renders {@code /metrics}: an explorer over the running app's error metrics.
 * Pick a source and a tag to group by; click a bar to filter on its value; carry a shared tag
 * to the other source. The whole state is in the URL.
 *
 * <p>Every link is built here, encoded, from the validated {@link MetricsCriteria}: the template
 * prints hrefs and coordinates, never builds them.
 */
@Controller
public class MetricsController {

    static final int CHART_WIDTH = 1000;
    static final int TIMELINE_HEIGHT = 200;
    /** The tag both sources carry, so a filter on it can be carried across. */
    static final String SHARED_TAG = "exception";

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final Observer observer = Observer.forClass(MetricsController.class);

    private final MetricsExplorer explorer;
    private final MetricsSource metrics;
    private final ZoneId zone;

    MetricsController(MetricsExplorer explorer, MetricsSource metrics) {
        this.explorer = explorer;
        this.metrics = metrics;
        this.zone = ZoneId.systemDefault();
    }

    @GetMapping("/metrics")
    String metrics(@RequestParam Map<String, String> params, Model model) {
        // the metrics page degrades rather than fails: without parameters it answers the default question
        Map<String, String> asked = observer.arguments("metrics", i -> i
                .notNull(params, "params"))
                .observe(Level.WARN)
                .whenValid(() -> params)
                .otherwise(Map::of);
        ExplorerView view = explorer.explore(asked, CurrentNaturalistView.isAdmin());
        model.addAttribute("page", page(view, metrics.health(), metrics::caches));
        return "metrics/page";
    }

    /**
     * The page for what the explorer and the gauges handed back. The question and the window's
     * start are what every section is drawn from, so a view without a valid question or a start
     * is observed at WARN and replaced by the default question with every section unanswered: the
     * metrics page degrades rather than fails. A section that is not a valid answer renders as not
     * answered, the way a store outage does. A gauge or cache reading that is not valid is left out.
     * The caches are asked for over the shown question's window, so they are asked only once that
     * question has been checked.
     */
    private MetricsPage page(ExplorerView view, MetricsAnswer<Gauge> given,
                             Function<Window, MetricsAnswer<CacheReading>> caches) {
        MethodObserver methodObserver = observer.forMethod("page");
        boolean drawable = !methodObserver.state(s -> s
                .notNull(view, "view")
                .criteria(view == null ? null : view.criteria(), "criteria")
                .notNull(view == null ? null : view.start(), "start"))
                .observe(Level.WARN)
                .isNotValid();
        ExplorerView shown = drawable ? view : unanswered();
        MetricsCriteria criteria = shown.criteria();
        MetricsAnswer<MetricSample> ranking = section(methodObserver, shown.ranking(), "ranking");
        MetricsAnswer<MetricSeries> timelineAnswer = section(methodObserver, shown.timeline(), "timeline");
        MetricsAnswer<MetricSample> seriesAnswer = section(methodObserver, shown.series(), "series");
        MetricsAnswer<Gauge> gauges = section(methodObserver, given, "health");
        MetricsAnswer<CacheReading> cacheAnswer = section(methodObserver, caches.apply(criteria.window()), "caches");

        RankedBars ranked = RankedBars.of(ranking.rows(), criteria.by(), CHART_WIDTH);
        List<LinkedBar> bars = ranked.bars().stream()
                .map(bar -> new LinkedBar(bar, filterHref(criteria, bar.label())))
                .toList();
        StackedTimeline timeline = StackedTimeline.of(timelineAnswer.rows(), criteria.by(), shown.start(),
                criteria.window().step(), criteria.window().buckets(), CHART_WIDTH, TIMELINE_HEIGHT);
        List<String> times = timeline.columns().stream()
                .map(c -> TIME.format(c.start().atZone(zone)))
                .toList();

        List<Link> sources = Arrays.stream(Source.values())
                .map(s -> new Link(label(s), href(MetricsCriteria.of(s, criteria.window())), s == criteria.source()))
                .toList();
        List<Link> windows = Arrays.stream(Window.values())
                .map(w -> new Link(w.key(), href(criteria.window(w)), w == criteria.window()))
                .toList();
        List<String> byOptions = List.copyOf(criteria.source().tags());
        List<Param> carried = new ArrayList<>();
        carried.add(new Param("source", criteria.source().key()));
        carried.add(new Param("window", criteria.window().key()));
        criteria.filters().forEach((tag, value) -> carried.add(new Param(tag, value)));
        String severityTag = SeverityFilter.tag(criteria.source());
        List<Link> severities = new ArrayList<>();
        severities.add(new Link("All", href(criteria.without(severityTag)), !criteria.filters().containsKey(severityTag)));
        for (SeverityFilter.Choice choice : SeverityFilter.choices(criteria.source())) {
            severities.add(new Link(choice.label(), href(criteria.with(severityTag, choice.value())),
                    choice.value().equals(criteria.filters().get(severityTag))));
        }
        List<Chip> chips = criteria.filters().entrySet().stream()
                .filter(f -> !SeverityFilter.isChoice(criteria.source(), f.getKey(), f.getValue()))
                .map(f -> new Chip(f.getKey(), f.getValue(), href(criteria.without(f.getKey()))))
                .toList();
        Optional<Link> carry = Optional.ofNullable(criteria.filters().get(SHARED_TAG))
                .map(value -> new Link("Show " + criteria.source().other().key() + " with "
                        + SHARED_TAG + " " + value,
                        href(MetricsCriteria.of(criteria.source().other(), criteria.window()).with(SHARED_TAG, value)),
                        false));

        List<MetricSample> series = seriesAnswer.rows().stream()
                .filter(methodObserver.validState(Level.WARN, (s, x) -> s.valueObject(x, "sample")))
                .toList();
        boolean named = criteria.source().tags().contains(MeterNames.NAME);
        SeriesTree tree = SeriesTree.of(series, named ? MeterNames.NAME : "uri", named ? "." : "/",
                seriesColumns(criteria));
        List<GaugeBar> gaugeBars = gauges.rows().stream()
                .map(GaugeBar::of)
                .flatMap(Optional::stream)
                .toList();
        List<CacheReading> cacheReadings = cacheAnswer.rows().stream()
                .filter(methodObserver.validState(Level.WARN, (s, x) -> s.valueObject(x, "cache")))
                .toList();

        List<String> messages = methodObserver
                .validState(shown.messages(), "messages", Level.WARN, (s, message) -> s.notBlank(message, "message"))
                .toList();

        return new MetricsPage(criteria, messages, sources, windows, byOptions, carried, severities, chips, carry,
                ranking.isAnswered(), ranked, bars,
                timelineAnswer.isAnswered(), timeline, times,
                seriesAnswer.isAnswered(), tree,
                gauges.isAnswered(), gaugeBars,
                cacheAnswer.isAnswered(), cacheReadings);
    }

    /**
     * The tags a series shows beside its count, in the source's order. A check's {@code name} already
     * starts with its class and method ({@code ConsoleErrorController.error.status404}), so a
     * source that has a name leaves those two columns out; grouping and filtering by them stay.
     * A tag the question filters on has the same value on every row, so it is left out too.
     */
    private static List<String> seriesColumns(MetricsCriteria criteria) {
        Source source = criteria.source();
        boolean named = source.tags().contains(MeterNames.NAME);
        return source.tags().stream()
                .filter(tag -> !named || !(tag.equals(MeterNames.CLASS) || tag.equals(MeterNames.METHOD)))
                .filter(tag -> !criteria.filters().containsKey(tag))
                .toList();
    }

    /** The default question, every section unanswered: what the page shows when the explorer handed back nothing usable. */
    private static ExplorerView unanswered() {
        MetricsCriteria criteria = MetricsCriteria.of(Source.OBSERVATIONS, Window.H24);
        return new ExplorerView(criteria, MetricsAnswer.unanswered(), MetricsAnswer.unanswered(),
                MetricsAnswer.unanswered(), Instant.now().minus(criteria.window().length()),
                List.of("The metrics explorer did not answer; showing observations for 24h"));
    }

    private static <T> MetricsAnswer<T> section(MethodObserver methodObserver, MetricsAnswer<T> answer,
                                                String name) {
        if (methodObserver.state(s -> s.valueObject(answer, name)).observe(Level.WARN).isNotValid()) {
            return MetricsAnswer.unanswered();
        }
        return answer;
    }

    private static String label(Source source) {
        return source == Source.OBSERVATIONS ? "Observations" : "Requests";
    }

    private static String filterHref(MetricsCriteria criteria, String value) {
        if ("(none)".equals(value)) {
            return href(criteria);
        }
        return href(criteria.with(criteria.by(), value));
    }

    private static String href(MetricsCriteria criteria) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath("/metrics")
                .queryParam("source", "{source}")
                .queryParam("window", "{window}")
                .queryParam("by", "{by}");
        List<Object> values = new ArrayList<>(List.of(criteria.source().key(), criteria.window().key(), criteria.by()));
        int i = 0;
        for (Map.Entry<String, String> filter : criteria.filters().entrySet()) {
            builder.queryParam(filter.getKey(), "{f" + i++ + "}");
            values.add(filter.getValue());
        }
        return builder.encode().buildAndExpand(values.toArray()).toUriString();
    }

    /** A link in a row of choices; {@code current} marks the one in force. */
    public record Link(String label, String href, boolean current) {
    }

    /** A name and value the group-by form sends back unchanged. */
    public record Param(String name, String value) {
    }

    /** An active filter and the link that removes it. */
    public record Chip(String tag, String value, String removeHref) {
    }

    /** A ranked bar and the link that filters on its value. */
    public record LinkedBar(RankedBars.Bar bar, String href) {
    }

    /** Everything the template prints. */
    public record MetricsPage(MetricsCriteria criteria,
                              List<String> messages,
                              List<Link> sources,
                              List<Link> windows,
                              List<String> byOptions,
                              List<Param> carried,
                              List<Link> severities,
                              List<Chip> chips,
                              Optional<Link> carry,
                              boolean rankingAnswered,
                              RankedBars ranked,
                              List<LinkedBar> bars,
                              boolean timelineAnswered,
                              StackedTimeline timeline,
                              List<String> times,
                              boolean seriesAnswered,
                              SeriesTree tree,
                              boolean healthAnswered,
                              List<GaugeBar> gauges,
                              boolean cachesAnswered,
                              List<CacheReading> caches) {
    }
}
