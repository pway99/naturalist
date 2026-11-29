package com.naturalist.insects.catalog;

import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.ddd.NamedValues;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectGenusName;
import com.naturalist.insects.InsectOrderName;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

/**
 * Insects-domain {@link EntityRefLinker}: maps insects-owned
 * {@code EntityName} types to detail-page URLs. The single place to look
 * when adding a new insects entity or moving an existing one.
 */
@DomainService
public class InsectsLinker implements EntityRefLinker {

    private static final Observer observer = Observer.forClass(InsectsLinker.class);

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
            case InsectSpeciesName n -> "/insects/" + NamedValues.value(n);
            case InsectGenusName n -> "/insects/genera/" + NamedValues.value(n);
            case InsectFamilyName n -> "/insects/families/" + NamedValues.value(n);
            case InsectOrderName n -> "/insects/orders/" + NamedValues.value(n);
            default -> null;
        };
    }
}
