package com.naturalist.library;

import com.naturalist.clades.Animalia;
import com.naturalist.clades.Arachnida;
import com.naturalist.clades.Clade;
import com.naturalist.clades.CladeCatalog;
import com.naturalist.clades.CladeName;
import com.naturalist.clades.CladeTraversal;
import com.naturalist.clades.Eukaryota;
import com.naturalist.clades.Plantae;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Builds the tree-of-life read models over the kernel's sealed {@link Clade}s. The kernel knows no EOL node and no
 * citation, so every step is a {@link CladeStep.Kind#BOOKMARK} with no node and no references.
 */
class CladeViewFactory {

    private static final Observer observer = Observer.forClass(CladeViewFactory.class);

    Optional<CladeView> buildByName(CladeName name) {
        MethodObserver methodObserver = observer.forMethod("buildByName");
        methodObserver.arguments(i -> i.entityName(name, "name")).throwWhenInvalid();
        Optional<Clade> found = Clade.find(name);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        Clade clade = found.get();

        List<CladeStep> ancestry = ancestorsOf(clade);
        CladeStep subject = toStep(clade, clade.description());
        List<CladeStep> children = childrenOf(clade);

        Map<CladeName, List<CladeStep>> narrower = new LinkedHashMap<>();
        for (Clade trailClade : CladeTraversal.ancestry(clade).reversed()) { // [root, ..., parent, clade]
            narrower.put(CladeName.of(trailClade.slug()), trailClade.equals(clade) ? children : childrenOf(trailClade));
        }

        CladeView view = new CladeView(subject, ancestry, children, Collections.unmodifiableMap(narrower));
        methodObserver.state(i -> i.readModel(view, "cladeView")).observe(Level.WARN);
        return Optional.of(view);
    }

    List<CladeStep> buildAncestry(CladeName name) {
        MethodObserver methodObserver = observer.forMethod("buildAncestry");
        methodObserver.arguments(i -> i.entityName(name, "name")).throwWhenInvalid();
        Optional<Clade> found = Clade.find(name);
        if (found.isEmpty()) {
            return List.of();
        }
        Clade clade = found.get();
        List<CladeStep> trail = new ArrayList<>(ancestorsOf(clade));
        trail.add(toStep(clade, null));
        List<CladeStep> ancestry = List.copyOf(trail);
        methodObserver.state(i -> i.valueObjectCollection(ancestry, "ancestry")).observe(Level.WARN);
        return ancestry;
    }

    TreeOfLifeQuery.CladeTreeNode buildTree() {
        TreeOfLifeQuery.CladeTreeNode tree = buildTreeNode(new Eukaryota());
        observer.state("buildTree", i -> i.readModel(tree, "tree")).observe(Level.WARN);
        return tree;
    }

    private TreeOfLifeQuery.CladeTreeNode buildTreeNode(Clade clade) {
        List<TreeOfLifeQuery.CladeTreeNode> children = CladeCatalog.childrenOf(clade).stream()
                .map(this::buildTreeNode)
                .toList();
        return TreeOfLifeQuery.CladeTreeNode.of(
                CladeName.of(clade.slug()), clade.displayName(), CladeRanks.rankFor(clade), children);
    }

    /**
     * The clade's child clades, each with its description.
     */
    private static List<CladeStep> childrenOf(Clade clade) {
        return CladeCatalog.childrenOf(clade).stream()
                .map(child -> toStep(child, child.description()))
                .toList();
    }

    /**
     * The clade's ancestors, the root first, its parent last; each without a description.
     */
    private static List<CladeStep> ancestorsOf(Clade clade) {
        return CladeTraversal.ancestry(clade).reversed().stream() // [root, ..., parent, clade]
                .filter(c -> !c.equals(clade))
                .map(c -> toStep(c, null))
                .toList();
    }

    private static CladeStep toStep(Clade clade, @Nullable Description description) {
        return CladeStep.of(CladeStep.Kind.BOOKMARK, CladeName.of(clade.slug()), clade.displayName(), null,
                CladeRanks.rankFor(clade), regionOf(clade), description, List.of());
    }

    /**
     * The part of the tree the clade sits in: the first of Arachnida, Plantae and Animalia its lineage passes,
     * else the root.
     */
    private static CladeRegion regionOf(Clade clade) {
        List<Clade> lineage = CladeTraversal.ancestry(clade);
        if (lineage.stream().anyMatch(Arachnida.class::isInstance)) {
            return CladeRegion.ARACHNID;
        }
        if (lineage.stream().anyMatch(Plantae.class::isInstance)) {
            return CladeRegion.PLANT;
        }
        if (lineage.stream().anyMatch(Animalia.class::isInstance)) {
            return CladeRegion.ANIMAL;
        }
        return CladeRegion.ROOT;
    }
}
