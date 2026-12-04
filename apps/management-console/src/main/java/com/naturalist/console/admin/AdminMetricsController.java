package com.naturalist.console.admin;

import com.naturalist.console.metrics.ExplorerQuery;
import com.naturalist.console.metrics.ExplorerView;
import com.naturalist.console.metrics.Gauge;
import com.naturalist.console.metrics.HealthGauges;
import com.naturalist.console.metrics.MetricSample;
import com.naturalist.console.metrics.MetricsAnswer;
import com.naturalist.console.metrics.MetricsExplorer;
import com.naturalist.console.metrics.RankedBars;
import com.naturalist.console.metrics.Source;
import com.naturalist.console.metrics.StackedTimeline;
import com.naturalist.console.metrics.Window;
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

    private final MetricsExplorer explorer;
    private final HealthGauges health;
    private final ZoneId zone;

    AdminMetricsController(MetricsExplorer explorer, HealthGauges health) {
        this.explorer = explorer;
        this.health = health;
        this.zone = ZoneId.systemDefault();
    }

    @GetMapping("/admin/metrics")
    String metrics(@RequestParam Map<String, String> params, Model model) {
        ExplorerView view = explorer.explore(params);
        ExplorerQuery query = view.query();
        model.addAttribute("page", page(view, query, health.read()));
        return "admin/metrics";
    }

    private MetricsPage page(ExplorerView view, ExplorerQuery query, MetricsAnswer<Gauge> gauges) {
        RankedBars ranked = RankedBars.of(view.ranking().rows(), query.by(), CHART_WIDTH);
        List<LinkedBar> bars = ranked.bars().stream()
                .map(bar -> new LinkedBar(bar, filterHref(query, bar.label())))
                .toList();
        StackedTimeline timeline = StackedTimeline.of(view.timeline().rows(), query.by(), view.start(),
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
        for (MetricSample sample : view.series().rows()) {
            List<String> row = new ArrayList<>(query.source().tags().stream().map(sample::label).toList());
            row.add(String.valueOf(Math.round(sample.value())));
            rows.add(row);
        }

        return new MetricsPage(query, view.messages(), sources, windows, groupBys, chips, carry,
                view.ranking().answered(), ranked, bars,
                view.timeline().answered(), timeline, times,
                view.series().answered(), rows,
                gauges);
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

    static String href(ExplorerQuery query) {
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
