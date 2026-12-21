package com.naturalist.insects;

import com.naturalist.ddd.ValueObject;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * One life stage on a species card.
 *
 * @param kind    the stage's slug: egg, larva, nymph, pupa, juvenile, adult
 * @param label   the stage in words
 * @param defence what the stage does with the defence chemistry, when it takes part
 */
public record InsectCardStage(String kind, String label, Description description, @Nullable InsectCardStageDefence defence)
        implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(kind, "kind")
                .notBlank(label, "label")
                .valueObject(description, "description")
                .valueObjectOrNull(defence, "defence");
    }
}
