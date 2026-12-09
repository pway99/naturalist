package com.naturalist.data;

import com.naturalist.ddd.Named;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.observability.Constraints;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies the FK enforcement path on {@link TestEntitySource#preSaveChecks}.
 * Two minimal fake entities — {@link Parent} and {@link Child} — exercise the
 * pass / miss / null-skip / update paths without pulling in any domain.
 */
class ForeignKeyConstraintTest {

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void insertWithResolvedForeignKeyPasses() {
        ParentSource parents = nte.getNamed(ParentSource.class);
        ChildSource children = nte.getNamed(ChildSource.class);

        parents.insert(new Parent("alpha"));
        children.insert(new Child("a1", "alpha"));

        assertThat(children.getByName("a1")).isPresent();
    }

    @Test
    void insertWithUnresolvedForeignKeyThrows() {
        // intentionally do not seed the parent — only get the child source
        ChildSource children = nte.getNamed(ChildSource.class);

        Child orphan = new Child("a1", "missing");

        assertThatThrownBy(() -> children.insert(orphan))
                .isInstanceOf(ForeignKeyConstraintException.class)
                .hasMessageContaining("parentName")
                .hasMessageContaining("missing");
    }

    @Test
    void nullForeignKeyValueIsSkipped() {
        ChildSource children = nte.getNamed(ChildSource.class);

        // null FK is a pass at the FK layer — record-invariant layer is the
        // place to forbid null when the FK is required.
        children.insert(new Child("a1", null));

        assertThat(children.getByName("a1")).isPresent();
    }

    @Test
    void updateWithUnresolvedForeignKeyThrows() {
        ParentSource parents = nte.getNamed(ParentSource.class);
        ChildSource children = nte.getNamed(ChildSource.class);

        parents.insert(new Parent("alpha"));
        children.insert(new Child("a1", "alpha"));

        Child rebound = new Child("a1", "missing");

        assertThatThrownBy(() -> children.update(rebound))
                .isInstanceOf(ForeignKeyConstraintException.class)
                .hasMessageContaining("missing");
    }

    @Test
    void lazySourceLoadingResolvesForeignKey() {
        // Reach for the child source first; the FK check lazily forces the
        // parent source to be constructed via NaturalistDatabase.getNamed —
        // the wiring an rdbms-shaped catalog relies on at startup.
        ChildSource children = nte.getNamed(ChildSource.class);
        ParentSource parents = nte.getNamed(ParentSource.class);
        parents.insert(new Parent("alpha"));

        children.insert(new Child("a1", "alpha"));

        assertThat(children.getByName("a1")).isPresent();
    }

    @Test
    void treeInsertWithKnownParentPasses() {
        NodeSource nodes = nte.getNamed(NodeSource.class);
        nodes.insert(new Node("root", null));

        nodes.insert(new Node("leaf", "root"));

        assertThat(nodes.getByName("leaf")).isPresent();
    }

    @Test
    void treeInsertWithUnknownParentThrows() {
        NodeSource nodes = nte.getNamed(NodeSource.class);

        assertThatThrownBy(() -> nodes.insert(new Node("leaf", "missing")))
                .isInstanceOf(ForeignKeyConstraintException.class)
                .hasMessageContaining("parentName")
                .hasMessageContaining("missing");
    }

    @Test
    void treeLoadAcceptsAChildListedBeforeItsParent() {
        LoadedNodeSource nodes = nte.getNamed(LoadedNodeSource.class);

        assertThat(nodes.getByName("leaf")).isPresent();
        assertThat(nodes.getByName("root")).isPresent();
    }

    @Test
    void treeLoadWithAnUnknownParentThrows() {
        assertThatThrownBy(() -> nte.getNamed(DanglingNodeSource.class))
                .hasRootCauseInstanceOf(ForeignKeyConstraintException.class)
                .rootCause()
                .hasMessageContaining("nowhere");
    }

    @Test
    void treeDeleteOfAParentThatKeepsAChildIsRefused() {
        LoadedNodeSource nodes = nte.getNamed(LoadedNodeSource.class);

        assertThatThrownBy(() -> nodes.delete(Set.of("root")))
                .isInstanceOf(ForeignKeyConstraintException.class)
                .hasMessageContaining("root");
    }

    @Test
    void treeDeleteOfAParentTogetherWithItsChildPasses() {
        LoadedNodeSource nodes = nte.getNamed(LoadedNodeSource.class);

        assertThat(nodes.delete(Set.of("root", "leaf"))).isEqualTo(2);
    }

    // ── fakes ────────────────────────────────────────────────────────────

    record Parent(String name) implements Named<String> {
        @Override
        public String key() {
            return name;
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i.notBlank(name, "name");
        }
    }

    record Child(String name, String parentName) implements Named<String> {
        @Override
        public String key() {
            return name;
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i.notBlank(name, "name");
        }
    }

    public static class ParentSource extends TestEntitySource<String, Parent> {
        public ParentSource(NaturalistDatabase database) {
            super(database);
        }
    }

    public static class ChildSource extends TestEntitySource<String, Child> {
        public ChildSource(NaturalistDatabase database) {
            super(database);
        }

        @Override
        protected List<ForeignKeyConstraint<Child, ?>> foreignKeyConstraints() {
            return List.of(ForeignKeyConstraint.of(
                    "parentName",
                    Child::parentName,
                    ParentSource.class));
        }
    }

    record Node(String name, String parentName) implements Named<String> {
        @Override
        public String key() {
            return name;
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i.notBlank(name, "name");
        }
    }

    /** A tree: each node's parent is a node of this same source. */
    public static class NodeSource extends TestEntitySource<String, Node> {
        public NodeSource(NaturalistDatabase database) {
            super(database);
        }

        @Override
        protected List<ForeignKeyConstraint<Node, ?>> foreignKeyConstraints() {
            return List.of(ForeignKeyConstraint.of("parentName", Node::parentName, NodeSource.class));
        }
    }

    /** The tree loaded from a file that lists the leaf before its root. */
    public static class LoadedNodeSource extends TestEntitySource<String, Node> {
        public LoadedNodeSource(NaturalistDatabase database) {
            super(database);
            loadFile("data/tree-nodes.json");
        }

        @Override
        protected List<ForeignKeyConstraint<Node, ?>> foreignKeyConstraints() {
            return List.of(ForeignKeyConstraint.of("parentName", Node::parentName, LoadedNodeSource.class));
        }
    }

    /** A file whose only node names a parent that does not exist. */
    public static class DanglingNodeSource extends TestEntitySource<String, Node> {
        public DanglingNodeSource(NaturalistDatabase database) {
            super(database);
            loadFile("data/tree-nodes-dangling.json");
        }

        @Override
        protected List<ForeignKeyConstraint<Node, ?>> foreignKeyConstraints() {
            return List.of(ForeignKeyConstraint.of("parentName", Node::parentName, DanglingNodeSource.class));
        }
    }
}
