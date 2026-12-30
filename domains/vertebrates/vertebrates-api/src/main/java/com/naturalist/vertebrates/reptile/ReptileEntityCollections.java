package com.naturalist.vertebrates.reptile;

import com.naturalist.vertebrates.VertebrateFactCollection;

import java.util.Collection;
import java.util.List;

/** The collections the reptile queries answer with (ADR-020). */
public interface ReptileEntityCollections {

    final class VenomCollection extends VertebrateFactCollection<ReptileVenom> {

        VenomCollection(Collection<ReptileVenom> items) {
            super(items);
        }

        public static VenomCollection of(Collection<ReptileVenom> items) {
            return new VenomCollection(items);
        }

        public static VenomCollection empty() {
            return new VenomCollection(List.of());
        }
    }

    final class BirthCollection extends VertebrateFactCollection<ReptileBirth> {

        BirthCollection(Collection<ReptileBirth> items) {
            super(items);
        }

        public static BirthCollection of(Collection<ReptileBirth> items) {
            return new BirthCollection(items);
        }

        public static BirthCollection empty() {
            return new BirthCollection(List.of());
        }
    }
}
