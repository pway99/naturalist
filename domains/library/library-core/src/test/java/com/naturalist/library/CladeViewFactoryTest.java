package com.naturalist.library;

import com.naturalist.clades.CladeName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinealRank;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class CladeViewFactoryTest {

    private static final Observer observer = Observer.forClass(CladeViewFactoryTest.class);

    private final CladeViewFactory factory = new CladeViewFactory();

    @Test
    void ancestryIsRootToParentOrder() {
        Optional<CladeView> result = factory.buildByName(CladeName.of("lepidoptera"));

        assertThat(result).isPresent();
        assertThat(names(result.get().ancestry()))
                .containsExactly("eukaryota", "animalia", "arthropoda", "insecta", "holometabola");
    }

    @Test
    void subjectIsExcludedFromAncestry() {
        Optional<CladeView> result = factory.buildByName(CladeName.of("lepidoptera"));

        assertThat(result).isPresent();
        assertThat(names(result.get().ancestry())).doesNotContain("lepidoptera");
    }

    @Test
    void subjectCarriesItsNameAndDisplayName() {
        Optional<CladeView> result = factory.buildByName(CladeName.of("lepidoptera"));

        assertThat(result).isPresent();
        assertThat(result.get().subject().name()).isEqualTo(CladeName.of("lepidoptera"));
        assertThat(result.get().subject().displayName()).isEqualTo("Lepidoptera");
    }

    @Test
    void everyStepIsABookmarkWithNoNodeAndNoReferences() {
        Optional<CladeView> result = factory.buildByName(CladeName.of("insecta"));

        assertThat(result).isPresent();
        CladeView view = result.get();
        List<CladeStep> steps = new ArrayList<>(view.ancestry());
        steps.add(view.subject());
        steps.addAll(view.children());
        assertThat(steps).allSatisfy(step -> {
            assertThat(step.kind()).isEqualTo(CladeStep.Kind.BOOKMARK);
            assertThat(step.node()).isNull();
            assertThat(step.references()).isEmpty();
        });
    }

    @Test
    void descriptionsFillTheSubjectAndChildrenOnly() {
        Optional<CladeView> result = factory.buildByName(CladeName.of("insecta"));

        assertThat(result).isPresent();
        CladeView view = result.get();
        assertThat(view.subject().description()).isNotNull();
        assertThat(view.subject().description().preschool()).isNotBlank();
        assertThat(view.children()).isNotEmpty().allSatisfy(child -> assertThat(child.description()).isNotNull());
        assertThat(view.ancestry()).isNotEmpty().allSatisfy(step -> assertThat(step.description()).isNull());
    }

    @Test
    void rankedCladesCarryTheirLinealRank() {
        Optional<CladeView> result = factory.buildByName(CladeName.of("lepidoptera"));

        assertThat(result).isPresent();
        CladeView view = result.get();

        assertThat(stepByName(view, "animalia").rank()).isEqualTo(Optional.of(LinealRank.KINGDOM));
        assertThat(stepByName(view, "arthropoda").rank()).isEqualTo(Optional.of(LinealRank.PHYLUM));
        assertThat(stepByName(view, "insecta").rank()).isEqualTo(Optional.of(LinealRank.CLASS));
        assertThat(view.subject().rank()).isEqualTo(Optional.of(LinealRank.ORDER));
    }

    @Test
    void ranklessCladesYieldEmptyRank() {
        Optional<CladeView> result = factory.buildByName(CladeName.of("lepidoptera"));

        assertThat(result).isPresent();
        CladeView view = result.get();

        assertThat(stepByName(view, "eukaryota").rank()).isEmpty();
        assertThat(stepByName(view, "holometabola").rank()).isEmpty();
    }

    @Test
    void papilionoideaIsRankless() {
        Optional<CladeView> result = factory.buildByName(CladeName.of("papilionoidea"));

        assertThat(result).isPresent();
        assertThat(result.get().subject().rank()).isEmpty();
    }

    @Test
    void childrenAreDirectDescendantsSortedByName() {
        Optional<CladeView> result = factory.buildByName(CladeName.of("insecta"));

        assertThat(result).isPresent();
        assertThat(names(result.get().children())).containsExactly("blattodea", "hemiptera", "holometabola");
    }

    @Test
    void rootCladeHasEmptyAncestry() {
        Optional<CladeView> result = factory.buildByName(CladeName.of("eukaryota"));

        assertThat(result).isPresent();
        assertThat(result.get().ancestry()).isEmpty();
    }

    @Test
    void unknownNameReturnsEmpty() {
        Optional<CladeView> result = factory.buildByName(CladeName.of("unobtainium"));

        assertThat(result).isEmpty();
    }

    @Test
    void ancestryRunsFromTheRootToTheSubject() {
        List<CladeStep> ancestry = factory.buildAncestry(CladeName.of("lepidoptera"));

        assertThat(names(ancestry)).containsExactly(
                "eukaryota", "animalia", "arthropoda", "insecta", "holometabola", "lepidoptera");
    }

    @Test
    void ancestryOfTheRootIsTheRootAlone() {
        List<CladeStep> ancestry = factory.buildAncestry(CladeName.of("eukaryota"));

        assertThat(names(ancestry)).containsExactly("eukaryota");
    }

    @Test
    void ancestryOfAnUnknownNameIsEmpty() {
        List<CladeStep> ancestry = factory.buildAncestry(CladeName.of("unobtainium"));

        assertThat(ancestry).isEmpty();
    }

    @Test
    void ancestryStepsCarryNoDescription() {
        List<CladeStep> ancestry = factory.buildAncestry(CladeName.of("lepidoptera"));

        assertThat(ancestry).allSatisfy(step -> assertThat(step.description()).isNull());
    }

    @Test
    void insectCladesSitInTheAnimalRegion() {
        assertThat(regionOf("lepidoptera")).isEqualTo(CladeRegion.ANIMAL);
        assertThat(regionOf("animalia")).isEqualTo(CladeRegion.ANIMAL);
    }

    @Test
    void plantCladesSitInThePlantRegion() {
        assertThat(regionOf("magnoliids")).isEqualTo(CladeRegion.PLANT);
        assertThat(regionOf("plantae")).isEqualTo(CladeRegion.PLANT);
    }

    @Test
    void arachnidaSitsInTheArachnidRegion() {
        assertThat(regionOf("arachnida")).isEqualTo(CladeRegion.ARACHNID);
    }

    @Test
    void eukaryotaSitsInTheRootRegion() {
        assertThat(regionOf("eukaryota")).isEqualTo(CladeRegion.ROOT);
    }

    @Test
    void eachAncestorCarriesItsOwnRegion() {
        Optional<CladeView> result = factory.buildByName(CladeName.of("arachnida"));

        assertThat(result).isPresent();
        assertThat(result.get().ancestry().stream().map(CladeStep::region).toList())
                .containsExactly(CladeRegion.ROOT, CladeRegion.ANIMAL, CladeRegion.ANIMAL);
    }

    @Test
    void treeRootIsEukaryota() {
        TreeOfLifeQuery.CladeTreeNode tree = factory.buildTree();

        assertThat(tree.name()).isEqualTo(CladeName.of("eukaryota"));
        assertThat(tree.rank()).isEmpty();
    }

    @Test
    void treeContainsNestedChildren() {
        TreeOfLifeQuery.CladeTreeNode tree = factory.buildTree();

        // Eukaryota roots two kingdoms — Animalia (insects) and Plantae (plants) — sorted by display name.
        assertThat(tree.children().stream().map(node -> NamedValues.value(node.name())).toList())
                .containsExactly("animalia", "plantae");
        TreeOfLifeQuery.CladeTreeNode animalia = tree.children().getFirst();
        assertThat(animalia.rank()).isEqualTo(Optional.of(LinealRank.KINGDOM));
    }

    @Test
    void builtTree_hasNoInvariantViolations() {
        MethodObserver methodObserver = observer.forMethod("builtTree_hasNoInvariantViolations");

        TreeOfLifeQuery.CladeTreeNode tree = factory.buildTree();

        assertThat(methodObserver.observable(tree, "tree").violations()).isEmpty();
    }

    // ----- narrower: the child clades of every named clade on the trail -----

    @Test
    void narrowerHoldsEveryNamedTrailClade() {
        CladeView view = factory.buildByName(CladeName.of("lepidoptera")).orElseThrow();

        assertThat(view.narrower().keySet()).extracting(NamedValues::value)
                .containsExactlyInAnyOrder("eukaryota", "animalia", "arthropoda", "insecta", "holometabola", "lepidoptera");
    }

    @Test
    void narrowerOfTheSubjectIsItsChildren() {
        CladeView view = factory.buildByName(CladeName.of("insecta")).orElseThrow();

        assertThat(view.narrower().get(CladeName.of("insecta"))).isEqualTo(view.children());
    }

    @Test
    void narrowerOfAnAncestorIsItsChildClades() {
        CladeView view = factory.buildByName(CladeName.of("lepidoptera")).orElseThrow();

        assertThat(names(view.narrower().get(CladeName.of("eukaryota")))).contains("animalia", "plantae");
        assertThat(names(view.narrower().get(CladeName.of("insecta")))).contains("holometabola", "hemiptera", "blattodea");
        assertThat(view.narrower().get(CladeName.of("eukaryota")))
                .filteredOn(step -> CladeName.of("plantae").equals(step.name()))
                .singleElement()
                .satisfies(plantae -> assertThat(plantae.region()).isEqualTo(CladeRegion.PLANT));
    }

    @Test
    void narrowerStepsCarryTheirDescriptions() {
        CladeView view = factory.buildByName(CladeName.of("lepidoptera")).orElseThrow();

        assertThat(view.narrower().values()).allSatisfy(children ->
                assertThat(children).allSatisfy(child -> assertThat(child.description()).isNotNull()));
    }

    @Test
    void builtView_withItsNarrowerClades_hasNoInvariantViolations() {
        MethodObserver methodObserver = observer.forMethod("builtView_withItsNarrowerClades_hasNoInvariantViolations");
        CladeView view = factory.buildByName(CladeName.of("troidini")).orElseThrow();

        assertThat(methodObserver.observable(view, "view").violations()).isEmpty();
    }

    private CladeRegion regionOf(String name) {
        Optional<CladeView> result = factory.buildByName(CladeName.of(name));
        assertThat(result).isPresent();
        return result.get().subject().region();
    }

    private static List<String> names(List<CladeStep> steps) {
        return steps.stream().map(step -> NamedValues.value(step.name())).toList();
    }

    private CladeStep stepByName(CladeView view, String name) {
        return view.ancestry().stream()
                .filter(s -> CladeName.of(name).equals(s.name()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no step named: " + name));
    }
}
