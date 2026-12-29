package com.naturalist.vertebrates;

import org.jspecify.annotations.Nullable;

/** One step of the rank ladder over a page: Birds, then order, family, genus, species. No {@code url} means this page. */
public record BreadcrumbSegment(String label, @Nullable String url, @Nullable String rank) {
}
