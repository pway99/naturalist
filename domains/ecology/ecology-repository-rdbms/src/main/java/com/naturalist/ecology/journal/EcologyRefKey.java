package com.naturalist.ecology.journal;

/**
 * A reference's stored (domain, rank, name) triple, used only as a MyBatis parameter for the batched row-value
 * {@code IN} lookups of the journal's participants. Fields are package-private and read by MyBatis via
 * {@code #{k.domain}} / {@code #{k.rank}} / {@code #{k.name}}.
 */
final class EcologyRefKey {
    final String domain;
    final String rank;
    final String name;

    EcologyRefKey(String domain, String rank, String name) {
        this.domain = domain;
        this.rank = rank;
        this.name = name;
    }
}
