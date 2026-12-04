package com.naturalist.console.admin;

import com.naturalist.console.metrics.ExplorerQuery;
import com.naturalist.console.metrics.ExplorerView;
import com.naturalist.console.metrics.Gauge;
import com.naturalist.console.metrics.HealthGauges;
import com.naturalist.console.metrics.MetricSample;
import com.naturalist.console.metrics.MetricSeries;
import com.naturalist.console.metrics.MetricsAnswer;
import com.naturalist.console.metrics.MetricsExplorer;
import com.naturalist.console.metrics.RankedBars;
import com.naturalist.console.metrics.Source;
import com.naturalist.console.metrics.StackedTimeline;
import com.naturalist.console.metrics.Window;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Renders {@code /admin/metrics}: an explorer over the running Prometheus's error metrics.
 * Pick a source and a tag to group by; click a bar to filter on its value; carry a shared tag
 * to the other source. The whole state is in the URL.
 *
 * <p>Every link is built here, encoded, from the validated {@link ExplorerQuery}: the template
 * prints hrefs and coordinates, never builds them.
 */
@Controller
public class AdminMetricsController {

    static final int CHART_WIDTH = 1000;
    static final int TIMELINE_HEIGHT = 200;
    /** The tag both sources carry, so a filter on it can be carried across. */
    static final String SHARED_TAG = "exception";

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final Observer observer = Observer.forClass(AdminMetricsController.class);

    private final MetricsExplorer explorer;
    private final HealthGauges health;
    private final ZoneId zone;

    AdminMetricsController(MetricsExplorer explorer, HealthGauges health) {
        this.explorer = Objects.requireNonNull(explorer, "explorer");
        this.health = Objects.requireNonNull(health, "health");
        this.zone = ZoneId.systemDefault();
    }

    @GetMapping("/admin/metrics")
    String metrics(@RequestParam Map<String, String> params, Model model) {
        model.addAttribute("page", page(explorer.explore(params), health.read()));
        return "admin/metrics";
    }

    /**
     * The page for what the explorer and the gauges handed back. The question and the window's
     * start are what every section is drawn from, so without them nothing renders (observed,
     * then thrown); a section that is not a valid answer renders as not answered, the way a
     * Prometheus outage does.
     */
    private MetricsPage page(ExplorerView view, MetricsAnswer<Gauge> given) {
        MethodObserver methodObserver = observer.forMethod("page");
        methodObserver.state(s -> s
                .notNull(view, "view")
                .notNull(view == null ? null : view.query(), "query")
                .notNull(view == null ? null : view.start(), "start"))
                .throwWhenInvalid();
        ExplorerQuery query = view.query();
        MetricsAnswer<MetricSample> ranking = section(methodObserver, view.ranking(), "ranking");
        MetricsAnswer<MetricSeries> timelineAnswer = section(methodObserver, view.timeline(), "timeline");
        MetricsAnswer<MetricSample> seriesAnswer = section(methodObserver, view.series(), "series");
        MetricsAnswer<Gauge> gauges = section(methodObserver, given, "health");

        RankedBars ranked = RankedBars.of(ranking.rows(), query.by(), CHART_WIDTH);
        List<LinkedBar> bars = ranked.bars().stream()
                .map(bar -> new LinkedBar(bar, filterHref(query, bar.label())))
                .toList();
        StackedTimeline timeline = StackedTimeline.of(timelineAnswer.rows(), query.by(), view.start(),
                query.window().step(), Window.BUCKETS, CHART_WIDTH, TIMELINE_HEIGHT);
        List<String> times = timeline.columns().stream()
                .map(c -> TIME.format(c.start().atZone(zone)))
                .toList();

        List<Link> sources = Arrays.stream(Source.values())
                .map(s -> new Link(label(s), href(ExplorerQuery.of(s, query.window())), s == query.source()))
                .toList();
        List<Link> windows = Arrays.stream(Window.values())
                .map(w -> new Link(w.key(), href(query.window(w)), w == query.window()))
                .toList();
        List<Link> groupBys = query.source().tags().stream()
                .map(t -> new Link(t, href(query.by(t)), t.equals(query.by())))
                .toList();
        List<Chip> chips = query.filters().entrySet().stream()
                .map(f -> new Chip(f.getKey(), f.getValue(), href(query.without(f.getKey()))))
                .toList();
        Optional<Link> carry = Optional.ofNullable(query.filters().get(SHARED_TAG))
                .map(value -> new Link("Show " + query.source().other().key() + " with "
                        + SHARED_TAG + " " + value,
                        href(ExplorerQuery.of(query.source().other(), query.window()).with(SHARED_TAG, value)),
                        false));

        List<List<String>> rows = new ArrayList<>();
        List<MetricSample> series = seriesAnswer.rows().stream()
                .filter(methodObserver.validState(Level.WARN, (s, x) -> s.valueObject(x, "sample")))
                .toList();
        for (MetricSample sample : series) {
            List<String> row = new ArrayList<>(query.source().tags().stream().map(sample::label).toList());
            row.add(String.valueOf(Math.round(sample.value())));
            rows.add(row);
        }

        return new MetricsPage(query, view.messages(), sources, windows, groupBys, chips, carry,
                ranking.isAnswered(), ranked, bars,
                timelineAnswer.isAnswered(), timeline, times,
                seriesAnswer.isAnswered(), rows,
                gauges);
    }

    private static <T> MetricsAnswer<T> section(MethodObserver methodObserver, MetricsAnswer<T> answer,
                                                String name) {
        if (methodObserver.state(s -> s.valueObject(answer, name)).observe(Level.WARN).isNotValid()) {
            return MetricsAnswer.unanswered();
        }
        return answer;
    }

    private static String label(Source source) {
        return source == Source.CHECKS ? "Checks" : "Requests";
    }

    private static String filterHref(ExplorerQuery query, String value) {
        if ("(none)".equals(value)) {
            return href(query);
        }
        return href(query.with(query.by(), value));
    }

    private static String href(ExplorerQuery query) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath("/admin/metrics")
                .queryParam("source", "{source}")
                .queryParam("window", "{window}")
                .queryParam("by", "{by}");
        List<Object> values = new ArrayList<>(List.of(query.source().key(), query.window().key(), query.by()));
        int i = 0;
        for (Map.Entry<String, String> filter : query.filters().entrySet()) {
            builder.queryParam(filter.getKey(), "{f" + i++ + "}");
            values.add(filter.getValue());
        }
        return builder.encode().buildAndExpand(values.toArray()).toUriString();
    }

    /** A link in a row of choices; {@code current} marks the one in force. */
    public record Link(String label, String href, boolean current) {
    }

    /** An active filter and the link that removes it. */
    public record Chip(String tag, String value, String removeHref) {
    }

    /** A ranked bar and the link that filters on its value. */
    public record LinkedBar(RankedBars.Bar bar, String href) {
    }

    /** Everything the template prints. */
    public record MetricsPage(ExplorerQuery query,
                              List<String> messages,
                              List<Link> sources,
                              List<Link> windows,
                              List<Link> groupBys,
                              List<Chip> chips,
                              Optional<Link> carry,
                              boolean rankingAnswered,
                              RankedBars ranked,
                              List<LinkedBar> bars,
                              boolean timelineAnswered,
                              StackedTimeline timeline,
                              List<String> times,
                              boolean seriesAnswered,
                              List<List<String>> rows,
                              MetricsAnswer<Gauge> health) {
    }
}
