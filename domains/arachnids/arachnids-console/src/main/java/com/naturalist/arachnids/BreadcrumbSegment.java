package com.naturalist.arachnids;

import org.jspecify.annotations.Nullable;

/**
 * One segment of the arachnid taxonomic breadcrumb — the header row that traces a record's Linnaean
 * placement, Arachnids → Order → Family → Genus → Species. The same shape the insects and plants consoles
 * render, so a record's placement reads the same in every console. {@code rank} is the rank label shown
 * above the segment name; null when none applies. {@code url} is null for the current page.
 */
public record BreadcrumbSegment(String label, @Nullable String url, Boolean currentPage, @Nullable String rank) {

    public static BreadcrumbSegment link(String label, String url, @Nullable String rank) {
        return new BreadcrumbSegment(label, url, false, rank);
    }

    public static BreadcrumbSegment current(String label, String rank) {
        return new BreadcrumbSegment(label, null, true, rank);
    }
}
