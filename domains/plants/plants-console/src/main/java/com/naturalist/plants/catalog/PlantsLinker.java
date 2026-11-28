package com.naturalist.plants.catalog;

import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.plants.PlantFamilyName;
import com.naturalist.plants.PlantOrderName;
import com.naturalist.plants.PlantGenusName;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.cultivar.CultivarName;
import com.naturalist.plants.heritage.SeedLineageName;
import com.naturalist.plants.management.PlantProgramName;
import com.naturalist.plants.phytochemistry.PhytochemicalConstituentName;

/**
 * Plants-domain {@link EntityRefLinker}: maps every plants-owned
 * {@code EntityName} type to the URL of its detail page on the plants
 * console. The single place to look when adding a new plants entity or
 * moving an existing one to a new route.
 * <p>
 * An invalid {@code ref} (null, or one whose name is null) is counted at WARN
 * and answered with {@code null}, so that row renders unlinked and the search
 * or panel carries on.
 */
@DomainService
public class PlantsLinker implements EntityRefLinker {

    private static final Observer observer = Observer.forClass(PlantsLinker.class);

    @Override
    public String linkFor(EntityRef ref) {
        // an invalid ref is counted and left unlinked, so the search or panel renders the rest
        if (observer.arguments("linkFor", i -> i.valueObject(ref, "ref"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return switch (ref.name()) {
            case PlantSpeciesName n -> "/plants/" + n.value();
            case PlantOrderName n -> "/plants/orders/" + n.value();
            case PlantFamilyName n -> "/plants/families/" + n.value();
            case PlantGenusName n -> "/plants/genera/" + n.value();
            case CultivarName n -> "/plants/cultivars/" + n.value();
            case SeedLineageName n -> "/plants/lineages/" + n.value();
            case PlantProgramName n -> "/plants/programs/" + n.value();
            case PhytochemicalConstituentName n -> "/plants/phytochemistry/" + n.value();
            default -> null;
        };
    }
}
