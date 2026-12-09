package com.naturalist.insects;

import com.naturalist.clades.CladeName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Resolves the tree-of-life clade an insect catalog page anchors its trail on: the deepest clade placement
 * across the page's lineage, the current entity's own first, else the class Insecta floor.
 *
 * <p>The catalog (Linnaean ranks) and the clade tree (evolutionary lineages) diverge: many catalogued taxa
 * carry no placement of their own (order Odonata, most families), and a placement names the deepest clade the
 * taxon belongs to, which may be no rank at all (genus {@code battus} sits in tribe {@code troidini}). A
 * catalog entity with no placement of its own is a genuine gap — a research invitation, not an error.
 */
final class InsectCladeAnchors {

    /** Every catalogued insect sits at least within class Insecta. */
    private static final CladeName FLOOR = CladeName.of("insecta");

    private static final Observer observer = Observer.forClass(InsectCladeAnchors.class);

    private InsectCladeAnchors() {
    }

    /**
     * @param lineage current entity first (deepest), then each ancestor; empty
     *                for rank-list pages.
     * @return the anchor clade plus a gap label (the current entity's display name)
     *         when the anchor is not the current entity's own placement.
     */
    static Anchor resolve(List<LineageEntry> lineage) {
        MethodObserver methodObserver = observer.forMethod("resolve");
        // no lineage answers the floor anchor, counted: the page still gets the trail every insect shares
        if (methodObserver.arguments(i -> i
                .notNull(lineage, "lineage"))
                .observe(Level.WARN)
                .isNotValid()) {
            return new Anchor(FLOOR, null);
        }
        String currentLabel = null;
        for (int index = 0; index < lineage.size(); index++) {
            LineageEntry entry = lineage.get(index);
            // a missing entry, or one placed by no clade name, is left out of the walk and counted: our lineage to fix
            if (methodObserver.arguments(i -> i
                    .notNull(entry, "entry")
                    .whenNotNull(entry, e -> e.entityNameOrNull(entry.placedIn(), "placedIn")))
                    .observe(Level.WARN)
                    .isNotValid()) {
                continue;
            }
            if (index == 0) {
                currentLabel = entry.displayName();
            }
            if (entry.placedIn() != null) {
                String gapLabel = (index == 0) ? null : currentLabel;
                return new Anchor(entry.placedIn(), gapLabel);
            }
        }
        return new Anchor(FLOOR, currentLabel);
    }

    /** One rank of a page's lineage: its clade placement, if it has one, and how the page names it. */
    record LineageEntry(@Nullable CladeName placedIn, String displayName) {
    }

    record Anchor(CladeName clade, String gapLabel) {
    }
}
