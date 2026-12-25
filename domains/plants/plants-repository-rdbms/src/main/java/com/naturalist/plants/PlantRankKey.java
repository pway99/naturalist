package com.naturalist.plants;

/**
 * A rank's stored (discriminator, slug) pair, used only as a MyBatis parameter for the batched
 * row-value {@code IN} lookups ({@code selectByRankKeys}, {@code selectByParentNames}). Fields are package-private and read by
 * MyBatis via {@code #{k.rank}} / {@code #{k.rankName}} (the same field access the DBOs use).
 */
final class PlantRankKey {
    final String rank;
    final String rankName;

    PlantRankKey(String rank, String rankName) {
        this.rank = rank;
        this.rankName = rankName;
    }
}
