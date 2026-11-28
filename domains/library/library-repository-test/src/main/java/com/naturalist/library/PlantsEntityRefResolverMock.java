package com.naturalist.library;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.Enums;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.plants.PlantRankName;
import com.naturalist.plants.PlantsDomain;
import com.naturalist.taxonomy.LinealRank;
import org.jspecify.annotations.Nullable;

/**
 * In-memory {@link EntityRefResolver} for plant-side citation subjects — the mock-stack
 * counterpart of {@code PlantsEntityRefResolver} in {@code plants-core}, and the plants sibling
 * of {@link InsectsEntityRefResolverMock}.
 *
 * <p>Same reason for existing as the insects mock: the production resolver is a
 * {@code @DomainService} in a {@code *-core}, which DAG rule 2 puts out of this module's reach,
 * so the mock stack ships an api-only equivalent. {@code PlantRankName} comes from
 * {@code identifiers}; only {@code PlantsDomain} needs {@code plants-api}.
 *
 * <p>Adding this is what the {@link EntityRefResolver#domain()} discriminator was for: two
 * resolvers now exist, and {@link CompositeEntityRefResolverMock} dispatches between them on the
 * domain slug rather than trying each and catching the rejection.
 *
 * <h2>Rejects SUBSPECIES, unlike the insects mock</h2>
 * {@code PlantRankName.of} admits ORDER, FAMILY, GENUS and SPECIES only — plants carries
 * infraspecific detail as a {@code Cultivar}, a separate axis. A stored {@code SUBSPECIES} row
 * therefore resolves to null here (counted at {@code WARN}) where the insects mock would accept it. The
 * domains' rank ladders genuinely differ; this is not an omission.
 */
final class PlantsEntityRefResolverMock implements EntityRefResolver {

    private static final Observer observer = Observer.forClass(PlantsEntityRefResolverMock.class);

    private static final PlantsDomain PLANTS = new PlantsDomain();

    @Override
    public DomainId domain() {
        return PLANTS;
    }

    @Override
    public String rankOf(EntityRef subject) {
        observer.arguments("rankOf", i -> i
                .valueObject(subject, "subject")
                .isTrue(subject, s -> s.name() instanceof PlantRankName, "isPlantRankName"))
                .throwWhenInvalid();
        return ((PlantRankName) subject.name()).rank().name();
    }

    @Override
    public @Nullable EntityRef resolve(String domain, String rank, String name) {
        MethodObserver methodObserver = observer.forMethod("resolve");
        if (methodObserver.arguments(i -> i
                .isTrue(PLANTS.value().equals(domain), "plantsDomain")
                .notBlank(rank, "rank")
                .enumValue(rank, LinealRank.class, "rank")
                .kebabFormat(name, "name"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        LinealRank linealRank = Enums.named(LinealRank.class, rank);
        if (methodObserver.state(s -> s
                .isTrue(linealRank, PlantRankName::isPlantRank, "plantRank"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        // PlantRankName is a sealed interface whose permits separately implement EntityName —
        // the conversion needs an explicit cast rather than a plain return.
        return new EntityRef(PLANTS, (EntityName) PlantRankName.of(name, linealRank));
    }
}
