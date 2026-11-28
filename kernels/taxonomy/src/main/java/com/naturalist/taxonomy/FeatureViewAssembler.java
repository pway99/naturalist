package com.naturalist.taxonomy;

import com.naturalist.ddd.EntityId;
import com.naturalist.observability.Level;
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
 * around what it cannot use. A null argument reads as empty, a null assignment is left out,
 * and an assignment without an ordinal sorts last (M1, an assembler that can carry on).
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
        observer.arguments("assemble", i -> i
                .identifier(subject, "subject")
                .observableCollection(ancestry, "ancestry")
                .observableCollection(assignments, "assignments")
                .notNull(resolved, "resolved"))
                .observe(Level.WARN);

        Map<RANK, List<OrganismFeatureAssignment<?, FID, RANK>>> byRank = new HashMap<>();
        if (assignments != null) {
            for (OrganismFeatureAssignment<?, FID, RANK> a : assignments) {
                if (a != null) {
                    byRank.computeIfAbsent(a.rankName(), k -> new ArrayList<>()).add(a);
                }
            }
        }

        List<OrganismFeatureView.RankGroup<RANK, FEATURE>> groups = new ArrayList<>();
        for (RANK rank : ancestry == null ? Set.<RANK>of() : ancestry) {
            List<OrganismFeatureAssignment<?, FID, RANK>> atRank = byRank.getOrDefault(rank, List.of());
            if (atRank.isEmpty()) continue;
            List<FEATURE> features = atRank.stream()
                    .sorted(Comparator.comparing(
                            (OrganismFeatureAssignment<?, FID, RANK> a) -> a.ordinal(),
                            Comparator.nullsLast(Comparator.<Integer>naturalOrder())))
                    .map(a -> resolved == null || a.featureId() == null ? null : resolved.get(a.featureId()))
                    .filter(Objects::nonNull)
                    .toList();
            if (!features.isEmpty()) {
                groups.add(new OrganismFeatureView.RankGroup<>(rank, features));
            }
        }
        return new OrganismFeatureView<>(subject, List.copyOf(groups));
    }
}
