package com.naturalist.insects;

import com.naturalist.catalog.AppRefLinker;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.NamedValues;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** The insect pages the naturalist app has: a species card at {@code /app/insects/<slug>}. */
@Component
class InsectsAppLinker implements AppRefLinker {

    @Override
    public @Nullable String appLinkFor(EntityRef ref) {
        // the graph hands over only refs it has checked; anything this domain has no card for is someone else's
        return ref != null && ref.name() instanceof InsectSpeciesName species
                ? "/app/insects/" + NamedValues.value(species)
                : null;
    }
}
