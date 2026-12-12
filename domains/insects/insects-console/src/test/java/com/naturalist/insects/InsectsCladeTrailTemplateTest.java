package com.naturalist.insects;

import com.naturalist.spring.console.ConsoleSliceTemplates;

import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.AuthoritySource;
import com.naturalist.authority.Citation;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeName;
import com.naturalist.ddd.WebAddress;
import com.naturalist.library.CladeRegion;
import com.naturalist.library.CladeStep;
import com.naturalist.taxonomy.LinealRank;
import gg.jte.output.StringOutput;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class InsectsCladeTrailTemplateTest {

    private static final Citation TROIDINI_SOURCE = new OnlineSource(CitationName.of("silva-brandao-2005-troidini"),
            new AuthorityReference(new AuthoritySource("doi", "Digital Object Identifier"),
                    WebAddress.of("https://doi.org/10.1016/j.ympev.2005.04.007")),
            "Phylogenetic relationships of butterflies of the tribe Troidini", "Silva-Brandão et al.", 2005, null);


    @Test
    void rendersCladeNodesLinkingIntoClades() {
        CladeStep eukaryota = step("eukaryota", "Eukaryota", CladeRegion.ROOT);
        CladeStep insecta = step("insecta", "Insecta", CladeRegion.ANIMAL);
        CladeTrail trail = new CladeTrail(List.of(eukaryota, insecta), List.of(), Map.of(
                CladeName.of("eukaryota"), List.of(step("animalia", "Animalia", CladeRegion.ANIMAL),
                        step("plantae", "Plantae", CladeRegion.PLANT)),
                CladeName.of("insecta"), List.of(step("holometabola", "Holometabola", CladeRegion.ANIMAL))), null);
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render(
                "insects/cladeTrail.jte", Map.of("trail", trail), output);

        String html = output.toString();
        assertThat(html).contains("class=\"clade-trail-label\"");
        assertThat(html).contains("Field-guide clades");
        // Every node lands in-console (/insects/clades), Eukaryota (the shared root) included,
        // so the row never strands the naturalist in the shared tree-of-life browser.
        assertThat(html).contains("href=\"/insects/clades/eukaryota\"");
        assertThat(html).contains("href=\"/insects/clades/insecta\"");
        assertThat(html).doesNotContain("not yet placed");
        // Hover dropdowns present each node's narrower clades — Insecta → Holometabola …
        assertThat(html).contains("clade-menu");
        assertThat(html).contains("href=\"/insects/clades/holometabola\"");
        // … and Eukaryota's dropdown reaches Plantae, crossing into the plants console.
        assertThat(html).contains("href=\"/plants/clades/plantae\"");
        // Never a link into the shared /clades browser.
        assertThat(html).doesNotContain("href=\"/clades/");
    }

    @Test
    void flagsABetweenRungsStepAsNotInEolsTree() {
        CladeStep papilionidae = step("papilionidae", "Papilionidae", CladeRegion.ANIMAL);
        CladeStep troidini = CladeStep.of(CladeStep.Kind.BETWEEN_RUNGS, CladeName.of("troidini"), "Troidini", null,
                null, Optional.empty(), CladeRegion.ANIMAL, null, List.of(TROIDINI_SOURCE));
        CladeTrail trail = new CladeTrail(List.of(papilionidae, troidini), List.of(), Map.of(), null);
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render(
                "insects/cladeTrail.jte", Map.of("trail", trail), output);

        String html = output.toString();
        assertThat(html).containsOnlyOnce("title=\"Not in EOL's tree\"");
        assertThat(html).contains("href=\"/insects/clades/troidini\"");
    }

    @Test
    void marksEachNodeWithItsRankOrAsAnUnrankedClade() {
        CladeStep animalia = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("animalia"), "Animalia", null, null,
                Optional.of(LinealRank.KINGDOM), CladeRegion.ANIMAL, null, List.of());
        CladeStep bilateria = CladeStep.of(CladeStep.Kind.EOL_NODE, null, "Bilateria", EolPageId.of("2884"), "Bilateria",
                Optional.empty(), CladeRegion.ANIMAL, null, List.of());
        CladeTrail trail = new CladeTrail(List.of(animalia), List.of(animalia, bilateria), Map.of(), null);
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render(
                "insects/cladeTrail.jte", Map.of("trail", trail), output);

        String html = output.toString();
        assertThat(html).contains("Evolutionary lineage");
        assertThat(html).contains("Field-guide clades");
        // A short lineage folds nothing.
        assertThat(html).doesNotContain("lineage-unfold");
        // A clade that also holds a rank names it, where the lineage meets the rank row …
        assertThat(html).contains("<span class=\"clade-rank\">Kingdom</span>");
        // … and an unranked clade is marked as one, its plain EOL node linking to our own EOL browser.
        assertThat(html).containsOnlyOnce("class=\"clade-rank clade-rank-none\"");
        assertThat(html).contains("href=\"/eol/pages/2884\"");
    }

    @Test
    void foldsTheMiddleOfALongLineage() {
        List<CladeStep> lineage = IntStream.range(0, 10)
                .mapToObj(i -> CladeStep.of(CladeStep.Kind.EOL_NODE, null, "Node" + i, EolPageId.of(String.valueOf(i + 1)),
                        null, Optional.empty(), CladeRegion.ANIMAL, null, List.of()))
                .toList();
        CladeTrail trail = new CladeTrail(List.of(), lineage, Map.of(), null);
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render(
                "insects/cladeTrail.jte", Map.of("trail", trail), output);

        String html = output.toString();
        // The first two and the last three show; the five between fold behind one toggle …
        assertThat(html).containsOnlyOnce("id=\"lineage-unfold\"");
        assertThat(html).contains("› 5 more");
        assertThat(html.split("lineage-step lineage-folded", -1)).hasSize(6);
        // … and every step is still on the page, for the toggle to show.
        assertThat(html).contains("Node0").contains("Node5").contains("Node9");
    }

    @Test
    void rendersGhostNodeForUnmappedEntity() {
        CladeTrail trail = new CladeTrail(List.of(step("insecta", "Insecta", CladeRegion.ANIMAL)), List.of(), Map.of(),
                "Coleoptera");
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render(
                "insects/cladeTrail.jte", Map.of("trail", trail), output);

        String html = output.toString();
        assertThat(html).contains("Coleoptera — not yet placed");
        assertThat(html).contains("href=\"/concepts/placing-clades\"");
    }

    private static CladeStep step(String name, String displayName, CladeRegion region) {
        return CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of(name), displayName, null, null, Optional.empty(), region,
                null, List.of());
    }
}
