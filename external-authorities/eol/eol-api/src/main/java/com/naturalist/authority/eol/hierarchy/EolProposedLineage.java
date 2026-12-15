package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The names a caller proposes for an organism, one per rank, any of which may be absent. {@code species} is
 * the full binomial.
 */
public record EolProposedLineage(
        @Nullable String kingdom,
        @Nullable String className,
        @Nullable String order,
        @Nullable String family,
        @Nullable String genus,
        @Nullable String species
) implements ValueObject {

    /** The non-blank names with their ranks, species first. */
    public List<Map.Entry<EolRank, String>> deepestFirst() {
        List<Map.Entry<EolRank, String>> deepest = new ArrayList<>();
        add(deepest, "species", species);
        add(deepest, "genus", genus);
        add(deepest, "family", family);
        add(deepest, "order", order);
        add(deepest, "class", className);
        add(deepest, "kingdom", kingdom);
        return List.copyOf(deepest);
    }

    private static void add(List<Map.Entry<EolRank, String>> into, String rank, @Nullable String name) {
        if (StringUtils.isNotBlank(name)) {
            into.add(Map.entry(EolRank.of(rank), name));
        }
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .isTrue(!deepestFirst().isEmpty(), "atLeastOneName");
    }
}
