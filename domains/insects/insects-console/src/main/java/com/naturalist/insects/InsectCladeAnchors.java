package com.naturalist.insects;

import com.naturalist.clades.Clade;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.List;
import java.util.Map;

/**
 * Resolves the deepest tree-of-life clade for an insect catalog lineage.
 *
 * <p>The catalog (Linnaean ranks) and the clade tree (evolutionary lineages)
 * diverge: many catalogued taxa have no clade node (e.g. order Coleoptera),
 * and some map to a clade under a different slug (e.g. genus {@code battus} →
 * tribe {@code troidini}). Slug-equality resolves the common case; the curated
 * {@link #OVERRIDE} map covers the divergent ones. A catalog entity with no
 * clade of its own is a genuine gap — a research invitation, not an error.
 */
final class InsectCladeAnchors {

    /**
     * Catalog slug → clade slug, for entities whose clade lives under a
     * different name (or a deeper clade the kernel models but the catalog
     * doesn't name identically). Keys may be genus or species slugs — the
     * resolver checks the deepest lineage entry first, so a species-level
     * entry wins over its genus. Extend as the naturalist maps more lineages;
     * a taxon absent here with no slug-equal clade is a genuine, honest gap.
     */
    private static final Map<String, String> OVERRIDE = Map.ofEntries(
            // Butterflies — pipevine swallowtail sits in tribe Troidini; the
            // other two butterflies have no family clade, so they anchor at the
            // Papilionoidea superfamily and gap honestly at their unmodelled family.
            Map.entry("battus", "troidini"),
            Map.entry("vanessa", "papilionoidea"),
            Map.entry("colias", "papilionoidea"),
            // Bees — Anthophila is the clade of all bees.
            Map.entry("apis", "anthophila"),
            Map.entry("xylocopa", "anthophila"),
            Map.entry("andrena", "anthophila"),
            Map.entry("halictus", "anthophila"),
            // Beewolf — an apoid wasp: within Apoidea but outside the bee clade.
            Map.entry("philanthus", "apoidea"),
            // Fruit flies — genus to its subfamily, each species to its subgenus.
            Map.entry("drosophila", "drosophilinae"),
            Map.entry("drosophila-melanogaster", "sophophora"),
            Map.entry("drosophila-funebris", "drosophila-sensu-stricto"),
            // Subterranean termite.
            Map.entry("reticulitermes", "termitoidae")
    );

    /** Every catalogued insect sits at least within class Insecta. */
    private static final String FLOOR = "insecta";

    private InsectCladeAnchors() {
    }

    /**
     * @param lineage current entity first (deepest), then each ancestor; empty
     *                for rank-list pages.
     * @return the anchor clade slug plus a gap label (the current entity's
     *         display name) when the current entity itself is unmapped.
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
            // an entry with no slug names no clade: left out of the walk and counted, our lineage to fix
            if (methodObserver.arguments(i -> i
                    .notNull(entry, "entry")
                    .whenNotNull(entry, e -> e.notNull(entry.slug(), "slug")))
                    .observe(Level.WARN)
                    .isNotValid()) {
                continue;
            }
            if (index == 0) {
                currentLabel = entry.displayName();
            }
            String cladeSlug = OVERRIDE.getOrDefault(entry.slug(), entry.slug());
            if (isClade(cladeSlug)) {
                String gapLabel = (index == 0) ? null : currentLabel;
                return new Anchor(cladeSlug, gapLabel);
            }
        }
        return new Anchor(FLOOR, currentLabel);
    }

    private static final Observer observer = Observer.forClass(InsectCladeAnchors.class);

    private static boolean isClade(String slug) {
        return Clade.find(slug).isPresent();
    }

    record LineageEntry(String slug, String displayName) {
    }

    record Anchor(String cladeSlug, String gapLabel) {
    }
}
