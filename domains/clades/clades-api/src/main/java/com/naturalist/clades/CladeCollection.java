package com.naturalist.clades;

import com.naturalist.ddd.BehavioralCollection;

import java.util.Collection;
import java.util.List;

/** The multi-result return type of {@link CladeQuery}'s aggregate reads: whole {@link Clade}s. */
public final class CladeCollection extends BehavioralCollection<Clade> {

    CladeCollection(Collection<Clade> items) {
        super(items);
    }

    public static CladeCollection of(Collection<Clade> items) {
        return new CladeCollection(items);
    }

    public static CladeCollection empty() {
        return new CladeCollection(List.of());
    }
}
