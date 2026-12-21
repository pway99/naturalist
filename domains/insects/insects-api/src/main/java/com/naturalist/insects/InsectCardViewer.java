package com.naturalist.insects;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Who is looking at a species card.
 *
 * @param collected whether the species is in the viewer's collection here; null when no one is signed in, or when
 *                  their collection could not be read, so the card says nothing rather than "not collected"
 */
public record InsectCardViewer(boolean signedIn, @Nullable Boolean collected) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i.isTrue(signedIn || collected == null, "collectedOnlyWhenSignedIn");
    }
}
