package com.naturalist.clues;

/** What a clue asks about the organism on the page. The order is the order clues are taken in. */
public enum ClueKind {
    /** Who has been recorded eating it. */
    EATEN_BY,
    /** Whose flowers it has been recorded at. */
    FLOWERS,
    /** Which plant its young have been recorded on. */
    YOUNG_ON,
    /** Who has been recorded at its flowers. */
    VISITORS,
    /** Whose young have been recorded on it. */
    YOUNG_OF,
    /** What it has been recorded eating. */
    EATS
}
