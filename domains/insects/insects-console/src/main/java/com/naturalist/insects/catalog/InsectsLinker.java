package com.naturalist.insects.catalog;

import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectGenusName;
import com.naturalist.insects.InsectOrderName;
import com.naturalist.insects.InsectSpeciesName;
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
        observer.arguments("linkFor", i -> i
                .valueObject(ref, "ref"))
                .throwWhenInvalid();
        return switch (ref.name()) {
            case InsectSpeciesName n -> "/insects/" + n.value();
            case InsectGenusName n -> "/insects/genera/" + n.value();
            case InsectFamilyName n -> "/insects/families/" + n.value();
            case InsectOrderName n -> "/insects/orders/" + n.value();
            default -> null;
        };
    }
}
