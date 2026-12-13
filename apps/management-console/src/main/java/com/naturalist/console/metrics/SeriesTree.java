package com.naturalist.console.metrics;

import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observability.metrics.MetricSample;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * A metric's series grouped as a path-compressed tree: the key tag's value is split on a
 * separator, samples sharing a prefix share a node, and a node with exactly one child and no
 * series of its own merges with that child so a chain reads as one label.
 *
 * @param roots the top-level nodes, largest total first
 */
public record SeriesTree(List<Node> roots) {

    private static final Observer observer = Observer.forClass(SeriesTree.class);

    public SeriesTree {
        roots = MetricViewCopies.list(roots);
    }

    /**
     * One node.
     *
     * @param label    the (possibly compressed) path segment
     * @param total    the sum of its own series counts and its children's totals
     * @param children the child nodes, largest total first
     * @param series   the series ending here, largest count first
     */
    public record Node(String label, long total, List<Node> children, List<Series> series) {

        public Node {
            children = MetricViewCopies.list(children);
            series = MetricViewCopies.list(series);
        }
    }

    /**
     * One series ending at a node.
     *
     * @param count the count, rounded for display
     * @param tags  the shown tags with a value, in the order asked for
     */
    public record Series(long count, List<Tag> tags) {

        public Series {
            tags = MetricViewCopies.list(tags);
        }
    }

    /** A tag name and its value. */
    public record Tag(String name, String value) {
    }

    public static SeriesTree of(List<MetricSample> samples, String keyTag, String separator,
                                List<String> shownTags) {
        MethodObserver methodObserver = observer.forMethod("of");
        boolean invalid = methodObserver.arguments(i -> i
                .notNull(samples, "samples")
                .notNull(keyTag, "keyTag")
                .notNull(separator, "separator")
                .notNull(shownTags, "shownTags"))
                .observe(Level.WARN)
                .isNotValid();
        if (invalid) {
            return new SeriesTree(List.of());
        }
        Builder root = new Builder("");
        samples.stream()
                .filter(methodObserver.validArguments(Level.WARN, (a, s) -> a.valueObject(s, "sample")))
                .forEach(sample -> insert(root, sample, keyTag, separator, shownTags));
        List<Node> roots = new ArrayList<>();
        for (Builder child : root.children.values()) {
            roots.add(build(compress(child, separator)));
        }
        roots.sort(NODE_ORDER);
        return new SeriesTree(roots);
    }

    private static final Comparator<Node> NODE_ORDER =
            Comparator.comparingLong(Node::total).reversed().thenComparing(Node::label);

    private static final class Builder {
        private String label;
        private final Map<String, Builder> children = new LinkedHashMap<>();
        private final List<Series> series = new ArrayList<>();

        private Builder(String label) {
            this.label = label;
        }
    }

    private static void insert(Builder root, MetricSample sample, String keyTag, String separator,
                               List<String> shownTags) {
        Builder node = root;
        for (String segment : segments(sample.label(keyTag), separator)) {
            node = node.children.computeIfAbsent(segment, Builder::new);
        }
        List<Tag> tags = new ArrayList<>();
        for (String name : shownTags) {
            if (name == null || name.equals(keyTag)) {
                continue;
            }
            String value = sample.labels().get(name);
            if (value != null && !value.isBlank()) {
                tags.add(new Tag(name, value));
            }
        }
        node.series.add(new Series(Math.round(sample.value()), tags));
    }

    private static List<String> segments(String key, String separator) {
        List<String> parts = new ArrayList<>(List.of(key.split(Pattern.quote(separator), -1)));
        if (parts.size() > 1 && parts.getFirst().isEmpty()) {
            parts.removeFirst();
            parts.set(0, separator + parts.getFirst());
        }
        return parts;
    }

    private static Builder compress(Builder node, String separator) {
        Map<String, Builder> compressed = new LinkedHashMap<>();
        for (Builder child : node.children.values()) {
            Builder c = compress(child, separator);
            compressed.put(c.label, c);
        }
        node.children.clear();
        node.children.putAll(compressed);
        if (node.children.size() == 1 && node.series.isEmpty()) {
            Builder only = node.children.values().iterator().next();
            only.label = node.label + separator + only.label;
            return only;
        }
        return node;
    }

    private static Node build(Builder node) {
        List<Node> children = new ArrayList<>();
        for (Builder child : node.children.values()) {
            children.add(build(child));
        }
        children.sort(NODE_ORDER);
        List<Series> series = new ArrayList<>(node.series);
        series.sort(Comparator.comparingLong(Series::count).reversed());
        long total = series.stream().mapToLong(Series::count).sum()
                + children.stream().mapToLong(Node::total).sum();
        return new Node(node.label, total, children, series);
    }
}
