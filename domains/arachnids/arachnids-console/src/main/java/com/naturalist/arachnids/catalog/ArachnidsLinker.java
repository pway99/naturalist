package com.naturalist.arachnids.catalog;

import com.naturalist.arachnids.ArachnidFamilyName;
import com.naturalist.arachnids.ArachnidGenusName;
import com.naturalist.arachnids.ArachnidOrderName;
import com.naturalist.arachnids.ArachnidSpeciesName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.ddd.NamedValues;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

/**
 * Arachnids-domain {@link EntityRefLinker}: maps arachnids-owned {@code EntityName} types to detail-page
 * URLs. The single place to look when adding a new arachnids entity or moving an existing one.
 */
@DomainService
public class ArachnidsLinker implements EntityRefLinker {

    private static final Observer observer = Observer.forClass(ArachnidsLinker.class);

    @Override
    public String linkFor(EntityRef ref) {
        // An invalid ref is counted and answered unlinked, so its row renders and the search carries on.
        if (observer.arguments("linkFor", i -> i
                .valueObject(ref, "ref"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return switch (ref.name()) {
            case ArachnidSpeciesName n -> "/arachnids/" + NamedValues.value(n);
            case ArachnidGenusName n -> "/arachnids/genera/" + NamedValues.value(n);
            case ArachnidFamilyName n -> "/arachnids/families/" + NamedValues.value(n);
            case ArachnidOrderName n -> "/arachnids/orders/" + NamedValues.value(n);
            default -> null;
        };
    }
}
