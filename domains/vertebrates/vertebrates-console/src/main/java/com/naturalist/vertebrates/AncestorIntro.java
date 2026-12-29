package com.naturalist.vertebrates;

/**
 * One collapsible panel on a rank page: the four-level description of what the page's subject belongs to. The
 * {@code storageKey} keeps the panel open across pages. The four strings are rendered HTML.
 */
public record AncestorIntro(String label, String storageKey, String preschool, String elementary, String secondary,
                            String university) {
}
