package com.naturalist.library;

import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GlossaryLinkerTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static GlossaryTerm term(String slug, String display) {
        return new GlossaryTerm(GlossaryTermName.of(slug), display, display + " means something.", null);
    }

    private static GlossaryLinker linker(GlossaryTerm... terms) {
        return GlossaryLinker.of(List.of(terms));
    }

    @Test
    void wrapsAKnownWholeWordTermInADefinitionPopover() {
        String html = linker(term("dorsum", "Dorsum")).linkHtml("spots on the dorsum here", "seed");

        assertThat(html).contains(
                "<button type=\"button\" class=\"glossary-link\" popovertarget=\"glossary-seed-dorsum\"");
        assertThat(html).contains(">dorsum</button>");
        assertThat(html).contains(
                "<span id=\"glossary-seed-dorsum\" popover class=\"info-popover-box glossary-popover\">");
        assertThat(html).contains("Dorsum means something.");
        assertThat(html).contains("<a href=\"/glossary/dorsum\">Open in glossary →</a>");
        assertThat(html).startsWith("spots on the ");
        assertThat(html).endsWith(" here");
    }

    @Test
    void foldsTheUsageExampleIntoThePopoverWhenPresent() {
        GlossaryTerm withExample = new GlossaryTerm(
                GlossaryTermName.of("dorsum"), "Dorsum", "The upper surface of an animal.",
                "Bold white spots on the dorsum.");
        String html = GlossaryLinker.of(List.of(withExample)).linkHtml("marks on the dorsum", "seed");

        assertThat(html).contains("<em class=\"glossary-example\">Bold white spots on the dorsum.</em>");
    }

    @Test
    void omitsTheExampleBlockWhenThereIsNone() {
        String html = linker(term("dorsum", "Dorsum")).linkHtml("the dorsum", "seed");

        assertThat(html).doesNotContain("glossary-example");
    }

    @Test
    void idSeedMakesThePopoverIdUnique() {
        GlossaryLinker linker = linker(term("dorsum", "Dorsum"));

        assertThat(linker.linkHtml("dorsum", "family-0")).contains("popovertarget=\"glossary-family-0-dorsum\"");
        assertThat(linker.linkHtml("dorsum", "family-1")).contains("popovertarget=\"glossary-family-1-dorsum\"");
    }

    @Test
    void matchesCaseInsensitivelyButPreservesTheMatchedCasing() {
        String html = linker(term("dorsum", "Dorsum")).linkHtml("Dorsum first", "seed");

        assertThat(html).contains(">Dorsum</button>");
        assertThat(html).contains("aria-label=\"Definition of Dorsum\"");
    }

    @Test
    void doesNotMatchInsideAnotherWord() {
        String html = linker(term("dorsum", "Dorsum")).linkHtml("an endorsement of dorsal marks", "seed");

        assertThat(html).doesNotContain("<button");
    }

    @Test
    void linksOnlyTheFirstOccurrenceOfEachTerm() {
        String html = linker(term("dorsum", "Dorsum")).linkHtml("dorsum and again dorsum", "seed");

        assertThat(html).containsOnlyOnce("<button");
        assertThat(html).endsWith("again dorsum");
    }

    @Test
    void prefersTheLongerTermOverAWordInsideIt() {
        String html = linker(term("field-mark", "field mark"), term("mark", "mark"))
                .linkHtml("a field mark to check", "seed");

        assertThat(html).contains("popovertarget=\"glossary-seed-field-mark\"");
        assertThat(html).contains(">field mark</button>");
        assertThat(html).doesNotContain("glossary-seed-mark");
    }

    @Test
    void escapesHtmlAndInjectsOnlyItsOwnMarkup() {
        String html = linker(term("dorsum", "Dorsum")).linkHtml("a <b>bold</b> & dark dorsum", "seed");

        assertThat(html).contains("&lt;b&gt;bold&lt;/b&gt;");
        assertThat(html).contains("&amp; dark");
        assertThat(html).doesNotContain("<b>");
        assertThat(html).contains(">dorsum</button>");
    }

    @Test
    void passesThroughEscapedTextWhenNoTermMatches() {
        String html = linker(term("dorsum", "Dorsum")).linkHtml("nothing to link < here", "seed");

        assertThat(html).isEqualTo("nothing to link &lt; here");
    }

    @Test
    void noneLinksNothingButStillEscapes() {
        String html = GlossaryLinker.none().linkHtml("plain <text> with dorsum", "seed");

        assertThat(html).isEqualTo("plain &lt;text&gt; with dorsum");
    }

    @Test
    void anInvalidTermIsCountedAsAnArgumentAndLeftOut() {
        String html = linker(term("wing", " "), term("dorsum", "Dorsum")).linkHtml("the dorsum", "seed");

        assertThat(html).contains(">dorsum</button>");
        assertThat(counts.violationsUnder("GlossaryLinker.of.term")).isNotEmpty()
                .allSatisfy(count -> assertThat(count.kind()).isEqualTo("argument"));
    }

    @Test
    void aTextThatIsNotThere_isCountedAndRendersAsNothing() {
        assertThat(linker(term("dorsum", "Dorsum")).linkHtml(null, "seed")).isEmpty();

        assertThat(counts.violations("GlossaryLinker.linkHtml.text")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("warn"));
    }
}
