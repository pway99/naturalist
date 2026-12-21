package com.naturalist.insects;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/**
 * The three tree rows an insect page shows, as the console's context bar shows them, each from the root down.
 *
 * @param lineage the evolutionary lineage: EOL's tree from the first of our clades down to the page's clade, ranked
 *                and unranked nodes alike. A reader folds its long middle; the steps are all here
 * @param clades  the field-guide clades: our clades on the trail, the page's clade last
 * @param ranks   the Linnaean ranks: the ranked clades down to Class Insecta, then the page's own ranks, the page's
 *                last
 * @param gap     the name of the page's entity when the catalogue has not placed it in a clade of its own, so the
 *                clades row ends above it; null when it is placed, and on a page of no one entity
 */
public record InsectTrees(List<InsectTreeStep> lineage, List<InsectCladeStep> clades, List<InsectRankStep> ranks,
                          @Nullable String gap) implements ReadModel {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .observableCollection(lineage, "lineage")
                .observableCollection(clades, "clades")
                .observableCollection(ranks, "ranks")
                .whenNotNull(gap, c -> c.notBlank(gap, "gap"));
    }
}
