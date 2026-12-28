package com.naturalist.observability;

import com.naturalist.ddd.ReadModel;
import com.naturalist.ddd.ValueObject;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/** The walk from an observed object down to every constraint below it: what each is named, and what the walk costs. */
class ConstraintWalkTest {

    private static final String SCOPE = "ConstraintWalkTest.observe.";
    private static final MethodObserver methodObserver = Observer.forClass(ConstraintWalkTest.class).forMethod("observe");

    private static final Leaf VALID = new Leaf("oak");
    private static final Leaf NAMELESS = new Leaf(null);
    private static final Leaf BLANK = new Leaf(" ");

    @Test
    void aRuleManyElementsBreak_isCountedOnce_withoutTheirPositions() {
        assertThat(names(methodObserver.arguments(i -> i
                .valueObjectCollection(List.of(VALID, NAMELESS, BLANK), "leaves"))))
                .containsExactly(SCOPE + "leaves.name");
    }

    @Test
    void aCollectionInsideACollection_addsNoPositionEither() {
        List<Branch> branches = List.of(new Branch(List.of(VALID), null), new Branch(List.of(VALID, NAMELESS), null));

        assertThat(names(methodObserver.arguments(i -> i.valueObjectCollection(branches, "branches"))))
                .containsExactly(SCOPE + "branches.leaves.name");
    }

    @Test
    void aMissingCollection_andAMissingElement_areCountedUnderTheCollectionsName() {
        assertThat(names(methodObserver.arguments(i -> i.valueObjectCollection(null, "leaves"))))
                .containsExactly(SCOPE + "leaves");
        assertThat(names(methodObserver.arguments(i -> i.valueObjectCollection(Arrays.asList(VALID, null), "leaves"))))
                .containsExactly(SCOPE + "leaves");
    }

    @Test
    void everyLevel_addsItsOwnName_andTheOrderIsTheOrderDeclared() {
        Branch tree = new Branch(List.of(VALID), new Branch(null, new Branch(List.of(BLANK), null)));

        InvariantObservation observed = methodObserver.observable(tree, "tree");

        assertThat(observed.constraints()).extracting(Constraint::name).containsExactly(
                SCOPE + "tree.leaves",
                SCOPE + "tree.next",
                SCOPE + "tree.next.leaves",
                SCOPE + "tree.next.next",
                SCOPE + "tree.next.next.leaves",
                SCOPE + "tree.next.next.leaves.name",
                SCOPE + "tree.next.next.next");
        assertThat(names(observed)).containsExactly(
                SCOPE + "tree.next.leaves", SCOPE + "tree.next.next.leaves.name");
    }

    @Test
    void theSameCheckTwice_isCountedOnce_andTwoChecksUnderOneName_areBothCounted() {
        assertThat(methodObserver.arguments(i -> i.isTrue(false, "open").isTrue(false, "open")).violations()).hasSize(1);
        assertThat(methodObserver.arguments(i -> i.isTrue(false, "open").isFalse(true, "open")).violations()).hasSize(2);
    }

    @Test
    void theWalk_neverHashesTheObjectsItObserves() {
        Unhashable tree = new Unhashable(" ", List.of(new Unhashable("leaf", List.of(), null)),
                new Unhashable("next", List.of(), null));

        InvariantObservation observed = methodObserver.observable(tree, "tree").observe(Level.WARN);

        assertThat(names(observed)).containsExactly(SCOPE + "tree.name");
        assertThat(observed.isNotValid()).isTrue();
    }

    private static List<String> names(InvariantObservation observed) {
        return observed.violations().stream().map(Constraint::name).toList();
    }

    private record Leaf(@Nullable String name) implements ValueObject {
        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i.notBlank(name, "name");
        }
    }

    private record Branch(@Nullable List<Leaf> leaves, @Nullable Branch next) implements ValueObject {
        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .valueObjectCollection(leaves, "leaves")
                    .valueObjectOrNull(next, "next");
        }
    }

    /** Hashing a domain object hashes everything below it, so a walk that did it at each level would cost far more. */
    private record Unhashable(String name, List<Unhashable> children, @Nullable Unhashable next) implements ReadModel {
        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notBlank(name, "name")
                    .observableCollection(children, "children")
                    .observableOrNull(next, "next");
        }

        @Override
        public int hashCode() {
            throw new AssertionError("the walk hashed an object it observes");
        }
    }
}
