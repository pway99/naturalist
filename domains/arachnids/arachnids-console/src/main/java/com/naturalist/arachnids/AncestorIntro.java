package com.naturalist.arachnids;

/**
 * One collapsible "ancestor intro" panel on a rank page: the four-level description of a taxonomic ancestor
 * of the page's subject (Class Arachnida, its order, family, genus), as the insects console shows them.
 * {@code storageKey} is the localStorage key that keeps the panel open across pages, one per rank type. The
 * four strings are pre-rendered HTML.
 */
public record AncestorIntro(String label, String storageKey,
                            String preschool, String elementary,
                            String secondary, String university) {
}
