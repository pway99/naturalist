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
import com.naturalist.fieldnotes.Description;
import com.naturalist.library.CladeRegion;
import com.naturalist.library.CladeStep;
import gg.jte.output.StringOutput;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Smoke test for {@code insects/clades/detail.jte} — a clade's page in the insect catalog:
 * insect taxa grouped by Linnaean rank (so the naturalist sees insect clades reach below
 * Order) plus narrower child clades, kept entirely in-console.
 */
class InsectsCladeDetailTemplateTest {

    private static final Citation TROIDINI_SOURCE = new OnlineSource(CitationName.of("silva-brandao-2005-troidini"),
            new AuthorityReference(new AuthoritySource("doi", "Digital Object Identifier"),
                    WebAddress.of("https://doi.org/10.1016/j.ympev.2005.04.007")),
            "Phylogenetic relationships of butterflies of the tribe Troidini", "Silva-Brandão et al.", 2005, null);


    @Test
    void cladeDetail_groupsTaxaByRankAndListsChildCladesInConsole() {
        CladeTrail trail = new CladeTrail(List.of(
                CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("eukaryota"), "Eukaryota", null, null, Optional.empty(),
                        CladeRegion.ROOT, null, List.of()),
                CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("holometabola"), "Holometabola", null, null, Optional.empty(),
                        CladeRegion.ANIMAL, null, List.of())), List.of(), Map.of(), null);

        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render("insects/clades/detail.jte", Map.of(
                "clade", CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("holometabola"), "Holometabola", null, null,
                        Optional.empty(), CladeRegion.ANIMAL, new Description("p", "e", "s", "u"), List.of()),
                "orders", List.of(new CladeTaxonCard("/insects/orders/lepidoptera", "Lepidoptera")),
                "species", List.of(new CladeTaxonCard("/insects/battus-philenor", "Battus philenor")),
                "childClades", List.of(CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("lepidoptera"), "Lepidoptera",
                        null, null, Optional.empty(), CladeRegion.ANIMAL, new Description("Butterflies and moths.", "e", "s", "u"),
                        List.of())),
                "cladeTrail", trail), output);

        String html = output.toString();
        // Taxa are grouped by rank, showing insect clades reach below Order (down to species).
        assertThat(html).contains("Orders in this clade");
        assertThat(html).contains("href=\"/insects/orders/lepidoptera\"");
        assertThat(html).contains("Species in this clade");
        assertThat(html).contains("Battus philenor");
        // Child clades drill deeper, staying in the insects console (never the shared browser).
        assertThat(html).contains("Clades within Holometabola");
        assertThat(html).contains("href=\"/insects/clades/lepidoptera\"");
        assertThat(html).contains("Butterflies and moths.");
        assertThat(html).doesNotContain("href=\"/clades/");
    }

    @Test
    void cladeDetail_aBookmarkShowsEolsNameAndLinksToItsEolPage() {
        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render("insects/clades/detail.jte", Map.of(
                "clade", CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of("holometabola"), "Holometabola",
                        EolPageId.of("3016961"), "Endopterygota", Optional.empty(), CladeRegion.ANIMAL,
                        new Description("p", "e", "s", "u"), List.of())), output);

        String html = output.toString();
        assertThat(html).contains("EOL: Endopterygota");
        assertThat(html).contains("href=\"https://eol.org/pages/3016961\"");
        assertThat(html).contains("href=\"/eol/pages/3016961\"");
        assertThat(html).doesNotContain("Not in EOL's tree");
    }

    @Test
    void cladeDetail_aBetweenRungsCladeIsFlaggedWithItsReferences() {
        StringOutput output = new StringOutput();
        ConsoleSliceTemplates.create().render("insects/clades/detail.jte", Map.of(
                "clade", CladeStep.of(CladeStep.Kind.BETWEEN_RUNGS, CladeName.of("troidini"), "Troidini", null, null,
                        Optional.empty(), CladeRegion.ANIMAL, new Description("p", "e", "s", "u"),
                        List.of(TROIDINI_SOURCE))), output);

        String html = output.toString();
        assertThat(html).contains("Not in EOL's tree");
        assertThat(html).contains("<a href=\"https://doi.org/10.1016/j.ympev.2005.04.007\" target=\"naturalist-citation\">"
                + "Phylogenetic relationships of butterflies of the tribe Troidini</a>");
        assertThat(html).doesNotContain("silva-brandao-2005-troidini");
        assertThat(html).doesNotContain("eol.org");
    }
}
