package com.naturalist.insects;

import com.naturalist.spring.console.ConsoleSliceTemplates;

import com.naturalist.clades.CladeName;
import com.naturalist.library.CladeRegion;
import com.naturalist.library.CladeStep;
import gg.jte.output.StringOutput;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class InsectsCladeTrailTemplateTest {

    @Test
    void rendersCladeNodesLinkingIntoClades() {
        CladeTrail trail = new CladeTrail(List.of(
                CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("eukaryota"), "Eukaryota", null, Optional.empty(),
                        CladeRegion.ROOT, null, List.of()),
                CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("insecta"), "Insecta", null, Optional.empty(),
                        CladeRegion.ANIMAL, null, List.of())), null);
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
    void rendersGhostNodeForUnmappedEntity() {
        CladeTrail trail = new CladeTrail(List.of(
                CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("insecta"), "Insecta", null, Optional.empty(),
                        CladeRegion.ANIMAL, null, List.of())), "Coleoptera");
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render(
                "insects/cladeTrail.jte", Map.of("trail", trail), output);

        String html = output.toString();
        assertThat(html).contains("Coleoptera — not yet placed");
        assertThat(html).contains("href=\"/concepts/placing-clades\"");
    }
}
