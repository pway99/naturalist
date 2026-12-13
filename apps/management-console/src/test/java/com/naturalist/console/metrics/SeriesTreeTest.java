package com.naturalist.console.metrics;

import com.naturalist.observability.metrics.MetricSample;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SeriesTreeTest {

    @Test
    void singleChildChainsCollapse() {
        SeriesTree tree = SeriesTree.of(List.of(
                sample("ConsoleErrorController.error.status404", 398),
                sample("ConsoleErrorController.error.status500", 14)), "name", ".", List.of("name", "level"));
        assertThat(tree.roots()).extracting(SeriesTree.Node::label).containsExactly("ConsoleErrorController.error");
        assertThat(tree.roots().getFirst().children()).extracting(SeriesTree.Node::label)
                .containsExactly("status404", "status500");
        assertThat(tree.roots().getFirst().total()).isEqualTo(412);
    }

    @Test
    void nodeWithOwnSeriesIsNotCompressed() {
        SeriesTree tree = SeriesTree.of(List.of(sample("A.b", 2), sample("A.b.c", 3)), "name", ".", List.of("name"));
        SeriesTree.Node ab = tree.roots().getFirst();
        assertThat(ab.label()).isEqualTo("A.b");
        assertThat(ab.series()).extracting(SeriesTree.Series::count).containsExactly(2L);
        assertThat(ab.children()).extracting(SeriesTree.Node::label).containsExactly("c");
        assertThat(ab.total()).isEqualTo(5);
    }

    @Test
    void totalsSumRoundedChildren() {
        SeriesTree tree = SeriesTree.of(List.of(sample("A.x", 1.4), sample("A.y", 1.4)), "name", ".", List.of("name"));
        assertThat(tree.roots().getFirst().total()).isEqualTo(2);
    }

    @Test
    void siblingsSortByTotalThenLabel() {
        SeriesTree tree = SeriesTree.of(List.of(sample("B.x", 1), sample("C.x", 5), sample("A.x", 1)),
                "name", ".", List.of("name"));
        assertThat(tree.roots()).extracting(SeriesTree.Node::label).containsExactly("C.x", "A.x", "B.x");
    }

    @Test
    void leafSeriesCarryTheOtherNonBlankTags() {
        SeriesTree tree = SeriesTree.of(List.of(
                sample("A.x", 3, "level", "error", "exception", "BadSql", "constraint", ""),
                sample("A.x", 1, "level", "warn")), "name", ".", List.of("name", "constraint", "level", "exception"));
        SeriesTree.Node ax = tree.roots().getFirst();
        assertThat(ax.series()).extracting(SeriesTree.Series::count).containsExactly(3L, 1L);
        assertThat(ax.series().getFirst().tags()).containsExactly(
                new SeriesTree.Tag("level", "error"), new SeriesTree.Tag("exception", "BadSql"));
    }

    @Test
    void uriTreeKeepsLeadingSlash() {
        List<MetricSample> samples = List.of(uri("/insects/orders", 2), uri("/insects/orders/{name}", 3), uri("/", 1));
        SeriesTree tree = SeriesTree.of(samples, "uri", "/", List.of("uri", "status"));
        assertThat(tree.roots()).extracting(SeriesTree.Node::label).containsExactly("/insects/orders", "/");
        assertThat(tree.roots().getFirst().children()).extracting(SeriesTree.Node::label).containsExactly("{name}");
    }

    @Test
    void missingKeyIsNone() {
        SeriesTree tree = SeriesTree.of(List.of(new MetricSample(Map.of(), 1.0)), "name", ".", List.of("name"));
        assertThat(tree.roots()).extracting(SeriesTree.Node::label).containsExactly("(none)");
    }

    @Test
    void argumentsItCannotBuildFromGiveAnEmptyTree() {
        assertThat(SeriesTree.of(null, "name", ".", List.of()).roots()).isEmpty();
        assertThat(SeriesTree.of(List.of(), "name", ".", List.of()).roots()).isEmpty();
    }

    private static MetricSample sample(String name, double count, String... tagPairs) {
        Map<String, String> labels = new HashMap<>();
        labels.put("name", name);
        for (int i = 0; i < tagPairs.length; i += 2) {
            labels.put(tagPairs[i], tagPairs[i + 1]);
        }
        return new MetricSample(labels, count);
    }

    private static MetricSample uri(String uri, double count) {
        return new MetricSample(Map.of("uri", uri), count);
    }
}
