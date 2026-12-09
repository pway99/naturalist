package com.naturalist.library;

/**
 * Which part of the tree of life a clade sits in, read from its lineage: under Arachnida, under Plantae, under
 * Animalia, or above all three (Eukaryota). The consoles route a clade's page by it — an arachnid clade to the
 * arachnids console, a plant clade to the plants console, every other animal clade to the insects console.
 */
public enum CladeRegion {
    ANIMAL,
    ARACHNID,
    PLANT,
    ROOT
}
