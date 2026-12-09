package com.naturalist.library;

import com.naturalist.authority.CitationName;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeName;
import com.naturalist.ddd.ValueObject;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.LinealRank;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * One step on a trail through the tree of life: a node of EOL's tree, a clade bookmarked on it, or a clade placed
 * between two of its rungs.
 *
 * @param kind        what the step is
 * @param name        the clade's name; null exactly when the step is an {@link Kind#EOL_NODE} no clade bookmarks
 * @param displayName what the step is shown as
 * @param node        the EOL page the step stands on; null for a step on no EOL node, and for an EOL node EOL
 *                    gives no page id (DH 3.2 has some, such as new subtribes)
 * @param rank        the Linnaean rank the step holds, when it holds one
 * @param region      the part of the tree the step sits in, which routes its page
 * @param description the clade's description on a clade's own page and its children; null on its ancestors
 * @param references  the citations the step rests on
 */
public record CladeStep(
        Kind kind,
        @Nullable CladeName name,
        String displayName,
        @Nullable EolPageId node,
        Optional<LinealRank> rank,
        CladeRegion region,
        @Nullable Description description,
        List<CitationName> references
) implements ValueObject {

    public enum Kind {
        EOL_NODE,
        BOOKMARK,
        BETWEEN_RUNGS
    }

    public static CladeStep of(Kind kind, @Nullable CladeName name, String displayName, @Nullable EolPageId node,
                               Optional<LinealRank> rank, CladeRegion region, @Nullable Description description,
                               List<CitationName> references) {
        return new CladeStep(kind, name, displayName, node, rank, region, description, references);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(kind, "kind")
                .when(kind == Kind.EOL_NODE, c -> c.isTrue(name == null, "eolNodeHasNoName"))
                .when(kind != Kind.EOL_NODE, c -> c.entityName(name, "name"))
                .notBlank(displayName, "displayName")
                .namedValueOrNull(node, "node")
                .notNull(rank, "rank")
                .notNull(region, "region")
                .valueObjectOrNull(description, "description")
                .entityNameCollection(references, "references");
    }
}
