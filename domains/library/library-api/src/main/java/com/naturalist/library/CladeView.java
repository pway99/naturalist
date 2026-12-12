package com.naturalist.library;

import com.naturalist.clades.CladeName;
import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A clade's page: the clade itself, its trail from the root, its child clades, and the child clades of every
 * named clade on the trail, so a trail's hover menus need no further read.
 *
 * @param subject  the clade
 * @param ancestry its ancestors, the root first, its parent last
 * @param children its child clades, each with its description
 * @param narrower the child clades of each named clade on the trail (each named ancestry step and the subject),
 *                 keyed by that clade's name, each with its description; the subject's entry is {@code children}, and
 *                 no key names a clade off the trail
 */
public record CladeView(
        CladeStep subject,
        List<CladeStep> ancestry,
        List<CladeStep> children,
        Map<CladeName, List<CladeStep>> narrower
) implements ReadModel {

    private static final Observer observer = Observer.forClass(CladeView.class);

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(subject, "subject")
                .valueObjectCollection(ancestry, "ancestry")
                .valueObjectCollection(children, "children")
                .notNull(narrower, "narrower")
                .whenNotNull(narrower, n -> n
                        .entityNameCollection(narrower.keySet(), "narrowerNames")
                        .isTrue(narrower.values().stream().allMatch(Objects::nonNull), "narrowerListsPresent")
                        .valueObjectCollection(narrowerSteps(), "narrowerSteps")
                        .isTrue(subjectNarrowerIsChildren(), "subjectNarrowerIsChildren")
                        .isTrue(narrowerKeysOnTrail(), "narrowerKeysOnTrail"));
    }

    /**
     * The clades of its {@link #ancestry}, the root first: the bookmarks and between-rungs clades, without the plain EOL
     * nodes between them. The tree-of-life row shows these, so it stays a row of clades beside the rank row.
     */
    public List<CladeStep> cladeAncestry() {
        // a view with no ancestry shows no clades above its subject: counted, the row renders on
        if (observer.state("cladeAncestry", s -> s
                .notNull(ancestry, "ancestry"))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of();
        }
        return ancestry.stream()
                .filter(Objects::nonNull)
                .filter(step -> step.kind() != CladeStep.Kind.EOL_NODE)
                .toList();
    }

    /** The subject's entry in {@link #narrower} is its {@link #children}; vacuous when either side is absent. */
    private boolean subjectNarrowerIsChildren() {
        if (subject == null || subject.name() == null || children == null) {
            return true;
        }
        return children.equals(narrower.get(subject.name()));
    }

    /** Every key of {@link #narrower} names the subject or a step of its ancestry. */
    private boolean narrowerKeysOnTrail() {
        Set<CladeName> trail = new HashSet<>();
        if (subject != null && subject.name() != null) {
            trail.add(subject.name());
        }
        if (ancestry != null) {
            ancestry.stream()
                    .filter(Objects::nonNull)
                    .map(CladeStep::name)
                    .filter(Objects::nonNull)
                    .forEach(trail::add);
        }
        return trail.containsAll(narrower.keySet());
    }

    /** Every step in {@link #narrower}, its absent lists left out (counted by {@code narrowerListsPresent}). */
    private List<CladeStep> narrowerSteps() {
        return narrower.values().stream()
                .filter(Objects::nonNull)
                .flatMap(List::stream)
                .toList();
    }

    /**
     * The evolutionary lineage down to the subject: EOL's tree from the first of the clades on the trail (the tree's root,
     * Eukaryota) to the subject itself, the bookmarks and plain EOL nodes alike, ranked and unranked. A between-rungs
     * clade is not on EOL's tree, so it is left out (the {@link #cladeAncestry} row carries it). A trail with no clade on
     * it runs from its first node.
     */
    public List<CladeStep> lineage() {
        // a view with no ancestry or subject shows no lineage: counted, the row renders on
        if (observer.state("lineage", s -> s
                .notNull(ancestry, "ancestry")
                .notNull(subject, "subject"))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of();
        }
        List<CladeStep> path = new ArrayList<>(ancestry);
        path.add(subject);
        int first = 0;
        while (first < path.size() && path.get(first) != null && path.get(first).kind() == CladeStep.Kind.EOL_NODE) {
            first++;
        }
        return path.subList(first == path.size() ? 0 : first, path.size()).stream()
                .filter(Objects::nonNull)
                .filter(step -> step.kind() != CladeStep.Kind.BETWEEN_RUNGS)
                .toList();
    }
}
