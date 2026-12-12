package com.naturalist.insects;

import java.util.List;

/**
 * One segment of the taxonomic breadcrumb. {@code rank} is the Linnaean-rank
 * label rendered above the segment name in the breadcrumb (e.g. "Kingdom",
 * "Order", "Species"); null when no rank label applies to this segment.
 */
public record BreadcrumbSegment(String label, String url, Boolean currentPage, String rank, List<BreadcrumbSegment> peers) {

    public static BreadcrumbSegment link(String label, String url) {
        return new BreadcrumbSegment(label, url, false, null, List.of());
    }

    public static BreadcrumbSegment link(String label, String url, String rank) {
        return new BreadcrumbSegment(label, url, false, rank, List.of());
    }

    public static BreadcrumbSegment text(String label) {
        return new BreadcrumbSegment(label, null, false, null, List.of());
    }

    public static BreadcrumbSegment text(String label, String rank) {
        return new BreadcrumbSegment(label, null, false, rank, List.of());
    }

    public static BreadcrumbSegment current(String label) {
        return new BreadcrumbSegment(label, null, true, null, List.of());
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
