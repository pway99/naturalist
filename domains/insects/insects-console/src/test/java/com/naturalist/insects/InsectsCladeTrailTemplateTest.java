package com.naturalist.insects;

import com.naturalist.spring.console.ConsoleSliceTemplates;

import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.AuthoritySource;
import com.naturalist.authority.Citation;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.clades.CladeName;
import com.naturalist.ddd.WebAddress;
import com.naturalist.library.CladeRegion;
import com.naturalist.library.CladeStep;
import gg.jte.output.StringOutput;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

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
        CladeTrail trail = new CladeTrail(List.of(eukaryota, insecta), Map.of(
                CladeName.of("eukaryota"), List.of(step("animalia", "Animalia", CladeRegion.ANIMAL),
                        step("plantae", "Plantae", CladeRegion.PLANT)),
                CladeName.of("insecta"), List.of(step("holometabola", "Holometabola", CladeRegion.ANIMAL))), null);
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render(
                "insects/cladeTrail.jte", Map.of("trail", trail), output);

        String html = output.toString();
        assertThat(html).contains("class=\"clade-trail-label\"");
        assertThat(html).contains("Tree of life");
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
        CladeTrail trail = new CladeTrail(List.of(papilionidae, troidini), Map.of(), null);
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render(
                "insects/cladeTrail.jte", Map.of("trail", trail), output);

        String html = output.toString();
        assertThat(html).containsOnlyOnce("title=\"Not in EOL's tree\"");
        assertThat(html).contains("href=\"/insects/clades/troidini\"");
    }

    @Test
    void rendersGhostNodeForUnmappedEntity() {
        CladeTrail trail = new CladeTrail(List.of(step("insecta", "Insecta", CladeRegion.ANIMAL)), Map.of(),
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
