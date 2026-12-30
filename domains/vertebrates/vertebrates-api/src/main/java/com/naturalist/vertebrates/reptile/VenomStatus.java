package com.naturalist.vertebrates.reptile;

/** What published sources say about a reptile's venom. When they disagree, the more cautious one is recorded. */
public enum VenomStatus {
    /** The bite is medically significant to people. */
    DANGEROUS,
    /** Venom or toxic saliva is reported, and not as dangerous to people. */
    MILD,
    /** It has no venom. */
    NOT_VENOMOUS
}
