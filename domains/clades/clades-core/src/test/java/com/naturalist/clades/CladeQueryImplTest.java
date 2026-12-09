package com.naturalist.clades;

import com.naturalist.authority.CitationName;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CladeQueryImplTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    CladeQuery query;

    @Test
    void getByName_assemblesTheCladeWithItsReferences() {
        Clade fabids = query.getByName(TestCladesIdentifiers.Clades.Fabids.name).orElseThrow();

        assertThat(fabids.info().isBetweenRungs()).isTrue();
        assertThat(fabids.citations()).containsExactly(CitationName.of("apg-iv-2016"));
        assertThat(fabids.references()).extracting(CladeReference::id)
                .containsExactly(TestCladesIdentifiers.Clades.Fabids.References.ApgIv);
    }

    @Test
    void getByName_bookmarkWithoutReferences_hasNone() {
        Clade rosids = query.getByName(TestCladesIdentifiers.Clades.Rosids.name).orElseThrow();

        assertThat(rosids.references()).isEmpty();
    }

    @Test
    void getByName_unknown_isEmpty() {
        assertThat(query.getByName(TestCladesIdentifiers.Clades.NotFound.name)).isEmpty();
    }

    @Test
    void getByName_rejectsNull() {
        assertThatThrownBy(() -> query.getByName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("name");
    }

    @Test
    void touchingEolNodes_lineageOfALegume_findsItsBookmarksAndFabidsWithReferences() {
        // Angiosperms, Eudicots, Superrosids, Rosids, Fabales: a legume's lineage on EOL's tree.
        Set<EolPageId> lineage = Set.of(
                EolPageId.of("282"), EolPageId.of("283"), EolPageId.of("47107716"),
                EolPageId.of("47107717"), EolPageId.of("4276"));

        CladeCollection clades = query.touchingEolNodes(lineage);

        assertThat(clades.stream().map(Clade::name))
                .contains(
                        TestCladesIdentifiers.Clades.Rosids.name,
                        TestCladesIdentifiers.Clades.Fabids.name,
                        TestCladesIdentifiers.Clades.Malvids.name)
                .doesNotContain(TestCladesIdentifiers.Clades.Anthophila.name);
        assertThat(clades.stream().filter(clade -> clade.info().isBetweenRungs()))
                .allMatch(clade -> !clade.references().isEmpty());
    }

    @Test
    void touchingEolNodes_empty_isEmpty() {
        assertThat(query.touchingEolNodes(Set.of()).isEmpty()).isTrue();
    }

    @Test
    void touchingEolNodes_rejectsNull() {
        assertThatThrownBy(() -> query.touchingEolNodes(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("nodes");
    }

    @Test
    void touchingEolNodes_rejectsNullElement() {
        Set<EolPageId> nodes = new HashSet<>();
        nodes.add(null);
        assertThatThrownBy(() -> query.touchingEolNodes(nodes))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("nodes");
    }

    @Test
    void touchingEolNodes_rejectsBlankNode() {
        assertThatThrownBy(() -> query.touchingEolNodes(Set.of(EolPageId.of(""))))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("nodes");
    }

    @Test
    void infos_findByNameSet_partialMatch_returnsKnownOnly() {
        assertThat(query.infos().findByNameSet(Set.of(
                TestCladesIdentifiers.Clades.Rosids.name,
                TestCladesIdentifiers.Clades.Sophophora.name,
                TestCladesIdentifiers.Clades.NotFound.name)).stream().map(CladeInfo::name))
                .containsExactlyInAnyOrder(
                        TestCladesIdentifiers.Clades.Rosids.name,
                        TestCladesIdentifiers.Clades.Sophophora.name);
    }

    @Test
    void references_forCladeNames_rejectsNull() {
        assertThatThrownBy(() -> query.references().forCladeNames(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("clades");
    }

    @Test
    void references_forCladeNames_empty_isEmpty() {
        assertThat(query.references().forCladeNames(Set.of()).isEmpty()).isTrue();
    }
}
