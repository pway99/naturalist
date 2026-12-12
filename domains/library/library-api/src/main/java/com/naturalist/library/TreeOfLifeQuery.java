package com.naturalist.library;

import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.clades.CladeName;
import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinealRank;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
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

        /** The nodes from this one down to the clade named {@code target}, both included; empty when it is not below. */
        private List<CladeTreeNode> pathTo(CladeName target) {
            if (name.equals(target)) {
                return List.of(this);
            }
            for (CladeTreeNode child : children) {
                List<CladeTreeNode> below = child.pathTo(target);
                if (!below.isEmpty()) {
                    List<CladeTreeNode> path = new ArrayList<>();
                    path.add(this);
                    path.addAll(below);
                    return path;
                }
            }
            return List.of();
        }

        /** Adds the highest nodes below this one that hold {@code rank}, without descending past them. */
        private void collectOfRank(LinealRank rank, List<CladeTreeNode> found) {
            for (CladeTreeNode child : children) {
                if (child.rank().filter(rank::equals).isPresent()) {
                    found.add(child);
                } else {
                    child.collectOfRank(rank, found);
                }
            }
        }

        /** Adds a route, {@code above} then this node, for this node when it is a catalogue, else for each catalogue below it. */
        private void collectRoutes(Set<CladeName> catalogues, List<CladeTreeNode> above, List<List<CladeTreeNode>> routes) {
            List<CladeTreeNode> route = new ArrayList<>(above);
            route.add(this);
            if (catalogues.contains(name)) {
                routes.add(List.copyOf(route));
                return;
            }
            for (CladeTreeNode child : children) {
                child.collectRoutes(catalogues, route, routes);
            }
        }

        private static final Observer observer = com.naturalist.observability.Observer.forClass(CladeTreeNode.class);

        /**
         * The ways across from the clade named {@code name} to its rank's other catalogues: one route per catalogue that lies
         * in a peer, a clade of the same Linnaean rank under the same nearest ranked ancestor (Plantae for Kingdom Animalia,
         * Arachnida for Class Insecta). Each route runs from the peer down to the catalogue clade, the peer alone when it is
         * the catalogue. Read from this node as the tree's root; empty when the clade is not in it, holds no rank, or no peer
         * holds a catalogue.
         */
        public List<List<CladeTreeNode>> peerRoutes(CladeName name, Set<CladeName> catalogues) {
            MethodObserver methodObserver = observer.forMethod("peerRoutes");
            // a caller that passes no clade or no catalogues is ours to fix: counted, and it shows no routes
            if (methodObserver.arguments(a -> a
                    .entityName(name, "name")
                    .entityNameCollection(catalogues, "catalogues"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return List.of();
            }
            // a malformed tree cannot be walked: counted, our tree to fix, and it shows no routes
            if (methodObserver.state(s -> s
                    .readModel(this, "tree"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return List.of();
            }
            List<CladeTreeNode> path = pathTo(name);
            if (path.isEmpty() || path.getLast().rank().isEmpty()) {
                return List.of();
            }
            LinealRank rank = path.getLast().rank().get();
            CladeTreeNode scope = this;
            for (CladeTreeNode ancestor : path.subList(0, path.size() - 1)) {
                if (ancestor.rank().isPresent()) {
                    scope = ancestor;
                }
            }
            List<CladeTreeNode> peers = new ArrayList<>();
            scope.collectOfRank(rank, peers);
            List<List<CladeTreeNode>> routes = new ArrayList<>();
            for (CladeTreeNode peer : peers) {
                if (!peer.name().equals(name)) {
                    peer.collectRoutes(catalogues, new ArrayList<>(), routes);
                }
            }
            return routes;
        }
    }
}
