package com.naturalist.plants;

import com.naturalist.clades.CladesTestContext;
import com.naturalist.spring.console.ConsoleSliceTemplates;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.library.CladeRegion;
import com.naturalist.library.CladeStep;
import com.naturalist.library.CladeView;
import com.naturalist.library.LibraryTestContext;
import gg.jte.output.StringOutput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Smoke test for {@code plants/cladeTrail.jte} — the phylogenetic tree-of-life row,
 * fed the shared library read model's {@link CladeView} (steps root→subject, and the
 * narrower clades of every step on the trail).
 */
class PlantsCladeTrailTemplateTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    LibraryTestContext library = LibraryTestContext.create(nte);

    CladesTestContext clades = CladesTestContext.create(nte);

    /** Piperales → magnoliids; the trail runs root→subject, Eukaryota → … → Magnoliids. */
    private PlantCladeTrail magnoliidTrail() {
        CladeView view = clades.treeOfLifeQuery().getByName(CladeName.of("magnoliids")).orElseThrow();
        List<CladeStep> steps = new ArrayList<>(view.ancestry());
        steps.add(view.subject());
        return new PlantCladeTrail(steps, view.lineage(), view.narrower(), null);
    }

    @Test
    void trailRunsRootToSubjectEndingAtMagnoliids() {
        // The trail is EOL's lineage from its root, Life; our clades are the named steps on it.
        assertThat(magnoliidTrail().steps().getFirst().displayName()).isEqualTo("Life");
        assertThat(magnoliidTrail().steps()).filteredOn(step -> step.name() != null)
                .extracting(step -> NamedValues.value(step.name()))
                .startsWith("eukaryota", "plantae")
                .endsWith("magnoliids");
    }

    @Test
    void rendersInConsoleLineageWithHoverDropdownsAndTheEukaryotaCrossover() {
        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render(
                "plants/cladeTrail.jte", Map.of("cladeTrail", magnoliidTrail()), output);

        String html = output.toString();
        assertThat(html).contains("Field-guide clades");
        // The evolutionary lineage row sits above it, each node marked with its rank or as a clade.
        assertThat(html).contains("data-context-row=\"lineage\"");
        assertThat(html).contains("class=\"clade-rank clade-rank-none\"");
        // Every node lands on an in-console clade page — even Eukaryota, the shared root.
        assertThat(html).contains("href=\"/plants/clades/eukaryota\"");
        assertThat(html).contains("href=\"/plants/clades/plantae\"");
        assertThat(html).contains("href=\"/plants/clades/magnoliids\"");
        // Hover dropdowns present each node's narrower clades — Angiosperms → Monocots …
        assertThat(html).contains("clade-menu");
        assertThat(html).contains("href=\"/plants/clades/monocots\"");
        // … and Eukaryota's dropdown reaches Animalia, crossing into the insects console.
        assertThat(html).contains("href=\"/insects/clades/animalia\"");
        // Never a link into the shared /clades tree-of-life browser.
        assertThat(html).doesNotContain("href=\"/clades/");
    }

    @Test
    void theCurrentCladeIsTheBoldUnlinkedNode() {
        PlantCladeTrail trail = magnoliidTrail();
        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render("plants/cladeTrail.jte", Map.of("cladeTrail",
                new PlantCladeTrail(trail.steps(), List.of(), trail.narrower(), CladeName.of("magnoliids"))), output);

        String html = output.toString();
        assertThat(html).contains("clade-trail-current");
        assertThat(html).contains("<strong>Magnoliids</strong>");
        assertThat(html).doesNotContain("class=\"clade-trail-node\" href=\"/plants/clades/magnoliids\"");
    }

    /** A clade page links its EOL node both out to eol.org and to the node's facts in our own EOL browser. */
    @Test
    void cladeDetail_linksItsEolPageAndItsFactsHere() {
        CladeStep clade = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("test-clade"), "Test clade",
                EolPageId.of("4077"), null, Optional.empty(), CladeRegion.PLANT, null, List.of());
        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render("plants/clades/detail.jte", Map.of("clade", clade), output);

        String html = output.toString();
        assertThat(html).contains("href=\"https://eol.org/pages/4077\"");
        assertThat(html).contains("href=\"/eol/pages/4077\"");
    }

    @Test
    void anEolNodeLinksToItsTaxonPageHere_orIsPlainTextWithNoPage() {
        CladeStep linked = CladeStep.of(CladeStep.Kind.EOL_NODE, null, "Mesangiospermae", EolPageId.of("4077"), null,
                Optional.empty(), CladeRegion.PLANT, null, List.of());
        CladeStep unlinked = CladeStep.of(CladeStep.Kind.EOL_NODE, null, "Unpaged node", null, null,
                Optional.empty(), CladeRegion.PLANT, null, List.of());
        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render("plants/cladeTrail.jte", Map.of("cladeTrail",
                new PlantCladeTrail(List.of(linked, unlinked), List.of(), Map.of(), null)), output);

        String html = output.toString();
        assertThat(html).contains("href=\"/eol/pages/4077\"");
        assertThat(html).doesNotContain("eol.org");
        assertThat(html).contains("<span class=\"clade-trail-node\">Unpaged node</span>");
    }

    @Test
    void surfacesTheMissingClassAsALearningLink() {
        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render(
                "plants/cladeTrail.jte", Map.of("cladeTrail", magnoliidTrail()), output);

        // Plants carry no Class rank (design D1). Rather than silently skipping it,
        // the trail links a learner to the four-level "What is a class?" concept, so
        // the supra-ordinal gap becomes a teaching moment rather than a blank.
        assertThat(output.toString()).contains("href=\"/concepts/class\"");
    }

    @Test
    void emptyTrailRendersNothing() {
        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render(
                "plants/cladeTrail.jte", Map.of("cladeTrail", PlantCladeTrail.none()), output);

        assertThat(output.toString()).doesNotContain("Field-guide clades");
    }
}
