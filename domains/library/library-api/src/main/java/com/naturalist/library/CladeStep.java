package com.naturalist.library;

import com.naturalist.authority.Citation;
import com.naturalist.authority.eol.Eol;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeName;
import com.naturalist.ddd.ValueObject;
import com.naturalist.ddd.WebAddress;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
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
 * @param eolName     EOL's canonical name for the node the step stands on, which a bookmark may show beside its own
 *                    display name ("Holometabola", EOL: "Endopterygota"); null for a step EOL's tree does not have
 * @param rank        the Linnaean rank the step holds, when it holds one
 * @param region      the part of the tree the step sits in, which routes its page
 * @param description the clade's description on a clade's own page and its children; null on its ancestors
 * @param references  the library citations the step rests on, each shown by its title and linked to its source
 */
public record CladeStep(
        Kind kind,
        @Nullable CladeName name,
        String displayName,
        @Nullable EolPageId node,
        @Nullable String eolName,
        Optional<LinealRank> rank,
        CladeRegion region,
        @Nullable Description description,
        List<Citation> references
) implements ValueObject {

    private static final Observer observer = Observer.forClass(CladeStep.class);

    public enum Kind {
        EOL_NODE,
        BOOKMARK,
        BETWEEN_RUNGS
    }

    public static CladeStep of(Kind kind, @Nullable CladeName name, String displayName, @Nullable EolPageId node,
                               @Nullable String eolName, Optional<LinealRank> rank, CladeRegion region,
                               @Nullable Description description, List<Citation> references) {
        return new CladeStep(kind, name, displayName, node, eolName, rank, region, description, references);
    }

    /**
     * The EOL page of the node the step stands on, or null when it stands on none. A malformed id is counted at WARN
     * and answered as null too: a page shows the step unlinked rather than failing.
     */
    public @Nullable WebAddress eolPage() {
        if (observer.state("eolPage", i -> i.namedValueOrNull(node, "node")).observe(Level.WARN).isNotValid()) {
            return null;
        }
        return node == null ? null : Eol.deepLink(node);
    }

    /** True when EOL names the step's node differently from the step's own display name. */
    public boolean eolNameDiffers() {
        return eolName != null && !eolName.equals(displayName);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(kind, "kind")
                .when(kind == Kind.EOL_NODE, c -> c.isTrue(name == null, "eolNodeHasNoName"))
                .when(kind != Kind.EOL_NODE, c -> c.entityName(name, "name"))
                .notBlank(displayName, "displayName")
                .namedValueOrNull(node, "node")
                .whenNotNull(eolName, c -> c.notBlank(eolName, "eolName"))
                .notNull(rank, "rank")
                .notNull(region, "region")
                .valueObjectOrNull(description, "description")
                .observableCollection(references, "references");
    }
}
