package com.naturalist.library.clade;

import com.naturalist.clades.CladeName;
import com.naturalist.library.TreeOfLifeQuery.CladeTreeNode;
import com.naturalist.spring.console.ConsoleSliceTemplates;
import gg.jte.output.StringOutput;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** {@code clades/tree.jte}: the clade browser links every clade to its page, and a root with no page to nothing. */
class CladesTreeTemplateTest {

    @Test
    void anUnlinkedRoot_isPlainText() {
        CladeTreeNode life = CladeTreeNode.of(CladeName.of("life"), "Life", Optional.empty(), List.of());
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render("clades/tree.jte", Map.of("root", life, "rootLinked", false), output);

        String html = output.toString();
        assertThat(html).contains("<span class=\"clade-tree-root\">Life</span>");
        assertThat(html).doesNotContain("href=\"/clades/life\"");
    }

    @Test
    void aLinkedRootAndItsChildren_linkToTheirPages() {
        CladeTreeNode animalia = CladeTreeNode.of(CladeName.of("animalia"), "Animalia", Optional.empty(), List.of());
        CladeTreeNode eukaryota = CladeTreeNode.of(CladeName.of("eukaryota"), "Eukaryota", Optional.empty(),
                List.of(animalia));
        StringOutput output = new StringOutput();

        ConsoleSliceTemplates.create().render("clades/tree.jte", Map.of("root", eukaryota, "rootLinked", true),
                output);

        String html = output.toString();
        assertThat(html).contains("href=\"/clades/eukaryota\"");
        assertThat(html).contains("href=\"/clades/animalia\"");
        assertThat(html).doesNotContain("clade-tree-root");
    }
}
