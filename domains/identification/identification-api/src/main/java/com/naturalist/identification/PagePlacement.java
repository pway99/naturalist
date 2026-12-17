package com.naturalist.identification;

import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.ddd.ValueObject;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * An EOL page a naturalist named, already placed in EOL's tree, and the naturalist who named it: what a
 * receiver needs to catalogue the page's taxon without a model answer.
 *
 * @param placement the page's placement; it must be placed
 * @param naturalist who named the page
 */
public record PagePlacement(EolPlacement placement, NaturalistName naturalist) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .readModel(placement, "placement")
                .whenNotNull(placement, c -> c.isTrue(placement.isPlaced(), "pagePlaced"))
                .entityName(naturalist, "naturalist");
    }
}
