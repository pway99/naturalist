package com.naturalist.arachnids;

import com.naturalist.clades.CladesTestContext;
import com.naturalist.spring.console.ConsoleSliceTemplates;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeName;
import com.naturalist.data.NaturalistTestExtension;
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
 * {@code arachnids/cladeTrail.jte}, fed the shared library read model's {@link CladeView}: the steps root → subject
 * and the narrower clades of every step on the trail.
 */
class ArachnidsCladeTrailTemplateTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    LibraryTestContext library = LibraryTestContext.create(nte);

    CladesTestContext clades = CladesTestContext.create(nte);

    /** Araneae → arachnida; the trail runs root → subject, Eukaryota → … → Arachnida. */
    private ArachnidCladeTrail arachnidaTrail(CladeName current) {
        CladeView view = clades.treeOfLifeQuery().getByName(CladeName.of("arachnida")).orElseThrow();
        List<CladeStep> steps = new ArrayList<>(view.ancestry());
        steps.add(view.subject());
        return new ArachnidCladeTrail(steps, view.lineage(), view.narrower(), current);
    }

    @Test
    void rendersEachNodeInTheConsoleThatOwnsIt_withHoverDropdowns() {
        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render(
                "arachnids/cladeTrail.jte", Map.of("cladeTrail", arachnidaTrail(null)), output);

        String html = output.toString();
        assertThat(html).contains("Field-guide clades");
        // The evolutionary lineage row sits above it, each node marked with its rank or as a clade.
        assertThat(html).contains("data-context-row=\"lineage\"");
        assertThat(html).contains("class=\"clade-rank clade-rank-none\"");
        assertThat(html).contains("href=\"/insects/clades/eukaryota\"");
        assertThat(html).contains("href=\"/insects/clades/arthropoda\"");
        assertThat(html).contains("href=\"/arachnids/clades/arachnida\"");
        // Arthropoda's dropdown offers Insecta, in the insects console; Eukaryota's reaches Plantae, in plants.
        assertThat(html).contains("clade-menu");
        assertThat(html).contains("href=\"/insects/clades/insecta\"");
        assertThat(html).contains("href=\"/plants/clades/plantae\"");
        assertThat(html).doesNotContain("href=\"/clades/");
    }

    @Test
    void theCurrentCladeIsTheBoldUnlinkedNode() {
        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render("arachnids/cladeTrail.jte",
                Map.of("cladeTrail", arachnidaTrail(CladeName.of("arachnida"))), output);

        String html = output.toString();
        assertThat(html).contains("clade-trail-current");
        assertThat(html).contains("<strong>Arachnida</strong>");
        assertThat(html).doesNotContain("class=\"clade-trail-node\" href=\"/arachnids/clades/arachnida\"");
    }

    /** A clade page links its EOL node both out to eol.org and to the node's facts in our own EOL browser. */
    @Test
    void cladeDetail_linksItsEolPageAndItsFactsHere() {
        CladeStep clade = CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("test-clade"), "Test clade",
                EolPageId.of("4077"), null, Optional.empty(), CladeRegion.ANIMAL, null, List.of());
        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render("arachnids/clades/detail.jte", Map.of("clade", clade), output);

        String html = output.toString();
        assertThat(html).contains("href=\"https://eol.org/pages/4077\"");
        assertThat(html).contains("href=\"/eol/pages/4077\"");
    }

    @Test
    void anEolNodeLinksToItsTaxonPageHere_orIsPlainTextWithNoPage() {
        CladeStep linked = CladeStep.of(CladeStep.Kind.EOL_NODE, null, "Chelicerata", EolPageId.of("2634"), null,
                Optional.empty(), CladeRegion.ANIMAL, null, List.of());
        CladeStep unlinked = CladeStep.of(CladeStep.Kind.EOL_NODE, null, "Unpaged node", null, null,
                Optional.empty(), CladeRegion.ANIMAL, null, List.of());
        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render("arachnids/cladeTrail.jte", Map.of("cladeTrail",
                new ArachnidCladeTrail(List.of(linked, unlinked), List.of(), Map.of(), null)), output);

        String html = output.toString();
        assertThat(html).contains("href=\"/eol/pages/2634\"");
        assertThat(html).doesNotContain("eol.org");
        assertThat(html).contains("<span class=\"clade-trail-node\">Unpaged node</span>");
    }

    @Test
    void emptyTrailRendersNothing() {
        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render(
                "arachnids/cladeTrail.jte", Map.of("cladeTrail", ArachnidCladeTrail.none()), output);

        assertThat(output.toString()).doesNotContain("Field-guide clades");
    }
}
