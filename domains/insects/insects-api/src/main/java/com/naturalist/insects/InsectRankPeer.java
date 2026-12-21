package com.naturalist.insects;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * Another catalogue at a rank step's rank, which the step's menu offers (Class Insecta offers Arachnida).
 *
 * @param label     "Arachnida", or "Animalia › Insecta" when the catalogue lies below the peer group
 * @param catalogue the slug of the catalogue's clade ("arachnida", "plantae")
 */
public record InsectRankPeer(String label, String catalogue) implements ReadModel {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(label, "label")
                .notBlank(catalogue, "catalogue");
    }
}
