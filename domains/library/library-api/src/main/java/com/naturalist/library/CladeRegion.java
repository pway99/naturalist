package com.naturalist.library;

/**
 * Which part of the tree of life a clade sits in, read from its lineage: under Arachnida, under Vertebrata, under
 * Plantae, under Animalia, or above them all (Eukaryota). The consoles route a clade's page by it — an arachnid clade
 * to the arachnids console, a plant clade to the plants console, and every other clade to the insects console, a
 * vertebrate one too until the vertebrates console exists.
 */
public enum CladeRegion {
    ANIMAL,
    ARACHNID,
    PLANT,
    ROOT,
    VERTEBRATE
}
