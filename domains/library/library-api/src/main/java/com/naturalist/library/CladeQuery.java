package com.naturalist.library;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.LinealRank;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

public interface CladeQuery {

    Optional<CladeView> getBySlug(String slug);

    CladeTreeNode tree();

    record CladeTreeNode(
            String slug,
            String displayName,
            Optional<LinealRank> rank,
            List<CladeTreeNode> children
    ) implements ReadModel {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .kebabFormat(slug, "slug")
                    .notBlank(displayName, "displayName")
                    .notNull(rank, "rank")
                    .observableCollection(children, "children");
        }
    }
}
