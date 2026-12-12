package com.naturalist.arachnids;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * One segment of the arachnid taxonomic breadcrumb — the header row that traces a record's Linnaean
 * placement, Kingdom → Phylum → Class Arachnida → Order → Family → Genus → Species. The same shape the insects and
 * plants consoles render, so a record's placement reads the same in every console. {@code rank} is the rank label
 * shown above the segment name; null when none applies. {@code url} is null for the current page.
 */
public record BreadcrumbSegment(String label, @Nullable String url, Boolean currentPage, @Nullable String rank, List<BreadcrumbSegment> peers) {

    public static BreadcrumbSegment link(String label, String url, @Nullable String rank) {
        return new BreadcrumbSegment(label, url, false, rank, List.of());
    }

    public static BreadcrumbSegment current(String label, String rank) {
        return new BreadcrumbSegment(label, null, true, rank, List.of());
    }

    /**
     * This segment with a menu of {@code peers}: links across to the catalogues of the groups that share its rank
     * (Kingdom Animalia offers Plantae; Class Insecta offers Arachnida).
     */
    public BreadcrumbSegment withPeers(List<BreadcrumbSegment> peers) {
        return new BreadcrumbSegment(label, url, currentPage, rank, peers);
    }
}
