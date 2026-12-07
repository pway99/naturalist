package com.naturalist.arachnids;

/**
 * A stored (rank, slug) pair, used only as a MyBatis parameter for the batched row-value {@code IN}
 * lookup {@code selectByParentNames}. Fields are package-private and read by MyBatis via
 * {@code #{k.rank}} / {@code #{k.name}}.
 */
final class ArachnidRankKey {
    final String rank;
    final String name;

    ArachnidRankKey(String rank, String name) {
        this.rank = rank;
        this.name = name;
    }
}
