package com.naturalist.library;

import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.clades.CladeName;
import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.LinealRank;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The tree of life as the consoles read it: a clade's page, its trail from the root, and the whole clade tree. The
 * only door to the tree for every domain outside library.
 */
public interface TreeOfLifeQuery {

    /**
     * The clade named {@code name} — its step, its ancestors and its child clades — or empty when no clade has the
     * name.
     */
    Optional<CladeView> getByName(CladeName name);

    /**
     * The same view as {@link #getByName}, but every step's {@code references} empty, answered without reading
     * anything: for clade trails and ancestor intros. {@link #getByName} is for a page that shows a clade's references.
     */
    Optional<CladeView> outline(CladeName name);

    /**
     * The node at the end of {@code lineage} as the tree of life shows it, structure only like {@link #outline}, and
     * with no description on its subject: every node of the lineage with the clades laid over it (a node a clade
     * bookmarks is that clade's step, and the between-rungs clades fall where they gather), the node itself the
     * subject. Its children and narrower clades are those of the named steps; a node no clade bookmarks has none. For
     * EOL's own taxon pages, which carry the same trail as a clade's page.
     */
    CladeView outlineOf(EolLineage lineage);

    /**
     * The trail to the clade named {@code name}: the root first, the clade itself last; empty when no clade has the
     * name.
     */
    List<CladeStep> ancestry(CladeName name);

    /**
     * The clade tree from its root (library-console's browser).
     */
    CladeTreeNode tree();

    record CladeTreeNode(
            CladeName name,
            String displayName,
            Optional<LinealRank> rank,
            List<CladeTreeNode> children
    ) implements ReadModel {

        public static CladeTreeNode of(CladeName name, String displayName, Optional<LinealRank> rank,
                                       List<CladeTreeNode> children) {
            return new CladeTreeNode(name, displayName, rank, children);
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .entityName(name, "name")
                    .notBlank(displayName, "displayName")
                    .notNull(rank, "rank")
                    .observableCollection(children, "children");
        }
    }
}
