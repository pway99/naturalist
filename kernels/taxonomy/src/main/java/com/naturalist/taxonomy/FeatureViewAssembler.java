package com.naturalist.taxonomy;

import com.naturalist.ddd.EntityId;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Builds an {@link OrganismFeatureView} from pre-fetched assignments and features.
 * Pure and repository-free so it can live in the kernel: the caller performs the
 * two batched reads (assignments across the ancestry, features by id) and passes
 * the results. Group order follows {@code ancestry} iteration order (ancestor-first);
 * within a rank, features are ordinal-sorted; empty ranks and unresolved ids drop out.
 * <p>
 * Never throws on its input: it observes what it was handed at {@code WARN} and renders
 * around what it cannot use. A missing argument or an invalid subject answers a view without groups, and a rank
 * or an assignment that breaks its own rules is left out (M1, an assembler that can carry on).
 */
public final class FeatureViewAssembler {

    private static final Observer observer = Observer.forClass(FeatureViewAssembler.class);

    private FeatureViewAssembler() {
    }

    public static <RANK extends RankName, FID extends EntityId, FEATURE>
            OrganismFeatureView<RANK, FEATURE> assemble(
            RANK subject,
            Set<RANK> ancestry,
            List<? extends OrganismFeatureAssignment<?, FID, RANK>> assignments,
            Map<FID, FEATURE> resolved) {
        MethodObserver methodObserver = observer.forMethod("assemble");
        if (methodObserver.arguments(i -> i
                .identifier(subject, "subject")
                .notNull(ancestry, "ancestry")
                .notNull(assignments, "assignments")
                .notNull(resolved, "resolved"))
                .observe(Level.WARN)
                .isNotValid()) {
            return new OrganismFeatureView<>(subject, List.of());
        }

        Map<RANK, List<OrganismFeatureAssignment<?, FID, RANK>>> byRank = new HashMap<>();
        assignments.stream()
                .filter(methodObserver.validArguments(Level.WARN, (i, a) -> i.namedEntity(a, "assignment")))
                .forEach(a -> byRank.computeIfAbsent(a.rankName(), k -> new ArrayList<>()).add(a));

        List<OrganismFeatureView.RankGroup<RANK, FEATURE>> groups = new ArrayList<>();
        List<RANK> ranks = ancestry.stream()
                .filter(methodObserver.validArguments(Level.WARN, (i, rank) -> i.identifier(rank, "rank")))
                .toList();
        for (RANK rank : ranks) {
            List<OrganismFeatureAssignment<?, FID, RANK>> atRank = byRank.getOrDefault(rank, List.of());
            if (atRank.isEmpty()) continue;
            List<FEATURE> features = atRank.stream()
                    .sorted(Comparator.comparing(OrganismFeatureAssignment::ordinal))
                    .map(a -> resolved.get(a.featureId()))
                    .filter(Objects::nonNull)
                    .toList();
            if (!features.isEmpty()) {
                groups.add(new OrganismFeatureView.RankGroup<>(rank, features));
            }
        }
        return new OrganismFeatureView<>(subject, List.copyOf(groups));
    }
}
