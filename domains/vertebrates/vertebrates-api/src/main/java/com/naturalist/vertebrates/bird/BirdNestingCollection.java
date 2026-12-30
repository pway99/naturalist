package com.naturalist.vertebrates.bird;

import com.naturalist.vertebrates.VertebrateFactCollection;

import java.util.Collection;
import java.util.List;

/** The nesting records a query answers with. */
public final class BirdNestingCollection extends VertebrateFactCollection<BirdNesting> {

    BirdNestingCollection(Collection<BirdNesting> items) {
        super(items);
    }

    public static BirdNestingCollection of(Collection<BirdNesting> items) {
        return new BirdNestingCollection(items);
    }

    public static BirdNestingCollection empty() {
        return new BirdNestingCollection(List.of());
    }
}
