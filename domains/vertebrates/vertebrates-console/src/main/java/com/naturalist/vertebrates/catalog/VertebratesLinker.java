package com.naturalist.vertebrates.catalog;

import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.vertebrates.VertebratePages;
import com.naturalist.vertebrates.VertebrateRankName;
import org.jspecify.annotations.Nullable;

/** Vertebrates-domain {@link EntityRefLinker}: maps every vertebrate rank name to its page. */
@DomainService
public class VertebratesLinker implements EntityRefLinker {

    private static final Observer observer = Observer.forClass(VertebratesLinker.class);

    @Override
    public @Nullable String linkFor(EntityRef ref) {
        // An invalid ref is counted and answered unlinked, so its row renders and the search carries on.
        if (observer.arguments("linkFor", i -> i
                .valueObject(ref, "ref"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return ref.name() instanceof VertebrateRankName name ? VertebratePages.of(name) : null;
    }
}
