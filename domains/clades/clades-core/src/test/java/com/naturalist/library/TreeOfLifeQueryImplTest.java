package com.naturalist.library;

import com.naturalist.authority.CitationName;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.Clade;
import com.naturalist.clades.CladeCommand;
import com.naturalist.clades.CladeInfo;
import com.naturalist.clades.CladeName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinealRank;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The tree of life as the consoles read it: the clades of the seed overlaid on EOL's lineages from the in-memory
 * EOL slice (Dynamic Hierarchy 3.2). The forest reads the clades, the lineages and the references once each; the
 * N+1 gate of {@link NaturalistTestExtension} fails a test that reads any of them per clade.
 */
class TreeOfLifeQueryImplTest {

    private static final Observer observer = Observer.forClass(TreeOfLifeQueryImplTest.class);

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    TreeOfLifeQuery query;

    @Wired
    CladeCommand cladeCommand;

    // ----- trails -----

    @Test
    void ancestry_ofABookmark_followsEolsLineageWithTheBookmarksOverlaid() {
        List<CladeStep> trail = query.ancestry(CladeName.of("anthophila"));

        assertThat(shown(trail)).containsExactly(
                "EOL_NODE Life", "EOL_NODE Cellular Organisms", "BOOKMARK Eukaryota", "EOL_NODE Opisthokonta",
                "BOOKMARK Animalia", "EOL_NODE Bilateria", "EOL_NODE Protostomia", "EOL_NODE Ecdysozoa",
                "BOOKMARK Arthropoda", "EOL_NODE Pancrustacea", "EOL_NODE Hexapoda", "BOOKMARK Insecta",
                "EOL_NODE Pterygota", "EOL_NODE Neoptera", "BOOKMARK Holometabola", "EOL_NODE Hymenoptera",
                "EOL_NODE Apocrita", "EOL_NODE Aculeata", "BOOKMARK Apoidea", "BOOKMARK Anthophila");
    }

    @Test
    void ancestry_aBookmarkCarriesEolsNameForItsNode() {
        CladeStep holometabola = named(query.ancestry(CladeName.of("anthophila")), "holometabola");

        assertThat(holometabola.kind()).isEqualTo(CladeStep.Kind.BOOKMARK);
        assertThat(holometabola.displayName()).isEqualTo("Holometabola");
        assertThat(holometabola.eolName()).isEqualTo("Endopterygota");
        assertThat(holometabola.node()).isEqualTo(EolPageId.of("3016961"));
    }

    @Test
    void ancestry_aPlainEolNodeHasNoNameAndLinksByItsPage() {
        CladeStep hymenoptera = query.ancestry(CladeName.of("anthophila")).stream()
                .filter(step -> step.displayName().equals("Hymenoptera"))
                .findFirst()
                .orElseThrow();

        assertThat(hymenoptera.kind()).isEqualTo(CladeStep.Kind.EOL_NODE);
        assertThat(hymenoptera.name()).isNull();
        assertThat(hymenoptera.node()).isNotNull();
        assertThat(hymenoptera.rank()).contains(LinealRank.ORDER);
        assertThat(hymenoptera.references()).isEmpty();
    }

    @Test
    void ancestry_ofABetweenRungsClade_endsAfterItsUpperNode() {
        List<CladeStep> trail = query.ancestry(CladeName.of("fabids"));

        assertThat(shown(trail.subList(trail.size() - 3, trail.size())))
                .containsExactly("BOOKMARK Superrosids", "BOOKMARK Rosids", "BETWEEN_RUNGS Fabids");
        CladeStep fabids = trail.getLast();
        assertThat(fabids.node()).isNull();
        assertThat(fabids.eolName()).isNull();
        assertThat(fabids.rank()).isEmpty();
        assertThat(fabids.references()).containsExactly(CitationName.of("apg-iv-2016"));
    }

    @Test
    void ancestry_betweenRungsCladesNestInsideEachOther() {
        List<CladeStep> trail = query.ancestry(CladeName.of("sophophora"));

        assertThat(shown(trail.subList(trail.size() - 4, trail.size()))).containsExactly(
                "EOL_NODE Drosophilidae", "BETWEEN_RUNGS Drosophilinae", "EOL_NODE Drosophila",
                "BETWEEN_RUNGS Sophophora");
    }

    @Test
    void ancestry_bookmarksWithoutReferencesCarryNone() {
        assertThat(named(query.ancestry(CladeName.of("anthophila")), "apoidea").references()).isEmpty();
    }

    @Test
    void ancestry_stepsCarryNoDescription() {
        assertThat(query.ancestry(CladeName.of("anthophila")))
                .allSatisfy(step -> assertThat(step.description()).isNull());
    }

    @Test
    void ancestry_unknownName_isEmpty() {
        assertThat(query.ancestry(CladeName.of("unobtainium"))).isEmpty();
    }

    @Test
    void ancestry_rejectsNull() {
        assertThatThrownBy(() -> query.ancestry(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("name");
    }

    // ----- regions and ranks -----

    @Test
    void region_followsTheLineage() {
        List<CladeStep> trail = query.ancestry(CladeName.of("arachnida"));

        assertThat(named(trail, "eukaryota").region()).isEqualTo(CladeRegion.ROOT);
        assertThat(named(trail, "animalia").region()).isEqualTo(CladeRegion.ANIMAL);
        assertThat(named(trail, "arthropoda").region()).isEqualTo(CladeRegion.ANIMAL);
        assertThat(trail.getLast().region()).isEqualTo(CladeRegion.ARACHNID);
        assertThat(trail.getFirst().region()).isEqualTo(CladeRegion.ROOT);
    }

    @Test
    void region_ofAPlantCladeIsPlant_andABetweenRungsCladeTakesItsUppers() {
        List<CladeStep> trail = query.ancestry(CladeName.of("fabids"));

        assertThat(named(trail, "plantae").region()).isEqualTo(CladeRegion.PLANT);
        assertThat(trail.getLast().region()).isEqualTo(CladeRegion.PLANT);
    }

    @Test
    void rank_isEolsWhereALinnaeanRankMatches() {
        List<CladeStep> trail = query.ancestry(CladeName.of("lepidoptera"));

        assertThat(named(trail, "arthropoda").rank()).contains(LinealRank.PHYLUM);
        assertThat(named(trail, "insecta").rank()).contains(LinealRank.CLASS);
        assertThat(trail.getLast().rank()).contains(LinealRank.ORDER);
        assertThat(named(trail, "eukaryota").rank()).isEmpty();
        assertThat(named(trail, "holometabola").rank()).isEmpty();
    }

    // ----- a clade's page -----

    @Test
    void getByName_theSubjectIsTheLastStepOfItsTrail_withItsDescription() {
        CladeView view = query.getByName(CladeName.of("anthophila")).orElseThrow();

        assertThat(view.subject().name()).isEqualTo(CladeName.of("anthophila"));
        assertThat(view.subject().description()).isNotNull();
        assertThat(view.ancestry().getLast().name()).isEqualTo(CladeName.of("apoidea"));
        assertThat(view.ancestry()).allSatisfy(step -> assertThat(step.description()).isNull());
    }

    @Test
    void getByName_childrenAreTheCladesWhoseParentItIs_byDisplayName() {
        CladeView insecta = query.getByName(CladeName.of("insecta")).orElseThrow();

        assertThat(names(insecta.children())).containsExactly("blattodea", "hemiptera", "holometabola");
        assertThat(insecta.children()).allSatisfy(child -> assertThat(child.description()).isNotNull());
    }

    @Test
    void getByName_aBetweenRungsCladeIsAChildOfItsUpperBookmark() {
        CladeView rosids = query.getByName(CladeName.of("rosids")).orElseThrow();

        assertThat(names(rosids.children())).containsExactly("fabids", "malvids");
        assertThat(rosids.children()).allSatisfy(child -> {
            assertThat(child.kind()).isEqualTo(CladeStep.Kind.BETWEEN_RUNGS);
            assertThat(child.references()).containsExactly(CitationName.of("apg-iv-2016"));
        });
    }

    @Test
    void getByName_nestedBetweenRungsClades() {
        CladeView drosophilinae = query.getByName(CladeName.of("drosophilinae")).orElseThrow();

        assertThat(names(drosophilinae.children())).containsExactly("drosophila-sensu-stricto", "sophophora");
        assertThat(named(drosophilinae.ancestry(), "holometabola")).isNotNull();
    }

    @Test
    void getByName_narrowerHoldsTheChildCladesOfEveryNamedTrailClade() {
        CladeView view = query.getByName(CladeName.of("lepidoptera")).orElseThrow();

        assertThat(view.narrower().keySet()).extracting(NamedValues::value).containsExactlyInAnyOrder(
                "eukaryota", "animalia", "arthropoda", "insecta", "holometabola", "lepidoptera");
        assertThat(view.narrower().get(CladeName.of("lepidoptera"))).isEqualTo(view.children());
        assertThat(names(view.narrower().get(CladeName.of("eukaryota")))).containsExactly("animalia", "plantae");
        assertThat(view.narrower().values()).allSatisfy(children ->
                assertThat(children).allSatisfy(child -> assertThat(child.description()).isNotNull()));
    }

    @Test
    void getByName_theRootHasOnlyPlainEolNodesAbove() {
        CladeView eukaryota = query.getByName(CladeName.of("eukaryota")).orElseThrow();

        assertThat(eukaryota.ancestry()).allSatisfy(step ->
                assertThat(step.kind()).isEqualTo(CladeStep.Kind.EOL_NODE));
        assertThat(eukaryota.subject().region()).isEqualTo(CladeRegion.ROOT);
    }

    @Test
    void getByName_builtViewsHaveNoInvariantViolations() {
        MethodObserver methodObserver = observer.forMethod("getByName_builtViewsHaveNoInvariantViolations");
        for (String name : List.of("troidini", "sophophora", "anthophila", "eukaryota", "commelinids")) {
            CladeView view = query.getByName(CladeName.of(name)).orElseThrow();

            assertThat(methodObserver.observable(view, "view").violations()).as(name).isEmpty();
        }
    }

    @Test
    void getByName_unknownName_isEmpty() {
        assertThat(query.getByName(CladeName.of("unobtainium"))).isEmpty();
    }

    @Test
    void getByName_rejectsNull() {
        assertThatThrownBy(() -> query.getByName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("name");
    }

    @Test
    void getByName_rejectsAMalformedName() {
        assertThatThrownBy(() -> query.getByName(CladeName.of("Not A Slug")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("name");
    }

    // ----- a clade EOL's tree lacks -----

    @Test
    void aBookmarkOnANodeEolLacks_standsAloneAndStaysOutOfTheTree() {
        cladeCommand.save(Clade.citing(CladeInfo.of(CladeName.of("lost-clade"), "Lost clade", description(),
                CladeInfo.OnEol.of(EolPageId.of("999999991"))), Set.of()));

        CladeView view = query.getByName(CladeName.of("lost-clade")).orElseThrow();
        assertThat(view.ancestry()).isEmpty();
        assertThat(view.children()).isEmpty();
        assertThat(view.subject().region()).isEqualTo(CladeRegion.ROOT);
        assertThat(view.subject().eolName()).isNull();
        assertThat(names(query.ancestry(CladeName.of("lost-clade")))).containsExactly("lost-clade");
        assertThat(query.tree().name()).isEqualTo(CladeName.of("eukaryota"));
    }

    // ----- the tree -----

    @Test
    void tree_isRootedAtEukaryota() {
        TreeOfLifeQuery.CladeTreeNode tree = query.tree();

        assertThat(tree.name()).isEqualTo(CladeName.of("eukaryota"));
        assertThat(tree.children().stream().map(node -> NamedValues.value(node.name())).toList())
                .containsExactly("animalia", "plantae");
        assertThat(tree.children().getFirst().rank()).contains(LinealRank.KINGDOM);
    }

    @Test
    void tree_holdsEveryCladeOnce() {
        List<String> all = new ArrayList<>();
        collect(query.tree(), all);

        assertThat(all).hasSize(32).doesNotHaveDuplicates().contains("fabids", "sophophora", "troidini");
    }

    @Test
    void tree_hasNoInvariantViolations() {
        MethodObserver methodObserver = observer.forMethod("tree_hasNoInvariantViolations");

        assertThat(methodObserver.observable(query.tree(), "tree").violations()).isEmpty();
    }

    private static void collect(TreeOfLifeQuery.CladeTreeNode node, List<String> into) {
        into.add(NamedValues.value(node.name()));
        node.children().forEach(child -> collect(child, into));
    }

    private static List<String> shown(List<CladeStep> steps) {
        return steps.stream().map(step -> step.kind() + " " + step.displayName()).toList();
    }

    private static List<String> names(List<CladeStep> steps) {
        return steps.stream().map(CladeStep::name).filter(Objects::nonNull).map(NamedValues::value).toList();
    }

    private static CladeStep named(List<CladeStep> steps, String name) {
        Optional<CladeStep> found = steps.stream().filter(step -> CladeName.of(name).equals(step.name())).findFirst();
        return found.orElseThrow(() -> new AssertionError("no step named " + name));
    }

    private static Description description() {
        return new Description("A preschool line.", "An elementary line.", "A secondary line.", "A university line.");
    }
}
