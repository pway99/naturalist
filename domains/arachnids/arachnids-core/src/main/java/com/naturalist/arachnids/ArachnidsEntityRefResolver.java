package com.naturalist.arachnids;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.Enums;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.library.EntityRefResolver;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinealRank;
import org.jspecify.annotations.Nullable;

/**
 * Production {@link EntityRefResolver} for arachnid-side subjects (a citation's, a journal participant's) — the
 * arachnids sibling of {@code PlantsEntityRefResolver}. Registered as a {@code @DomainService} bean so the app
 * can composite it with the other subject domains' resolvers.
 *
 * <p>The rank discriminator lives in the concrete {@link ArachnidRankName} permit, so both directions dispatch
 * on it: {@link #rankOf} reads {@code rank()} off the typed name, {@link #resolve} rebuilds the permit via
 * {@link ArachnidRankName#of(String, LinealRank)}. The stored rank matters because {@code EntityName} equality
 * is class-qualified while the stored form is three flat slugs: dropping the rank would alias a genus and a
 * species that share a slug.
 *
 * <p>Four ranks, no subspecies: a stored {@code SUBSPECIES} row resolves to null here (counted), the domains'
 * rank ladders differing, not a defect.
 */
@DomainService
public final class ArachnidsEntityRefResolver implements EntityRefResolver {

    private static final Observer observer = Observer.forClass(ArachnidsEntityRefResolver.class);

    private static final ArachnidsDomain ARACHNIDS = new ArachnidsDomain();

    @Override
    public DomainId domain() {
        return ARACHNIDS;
    }

    @Override
    public String rankOf(EntityRef subject) {
        observer.arguments("rankOf", i -> i
                .valueObject(subject, "subject")
                .isTrue(subject, s -> s.name() instanceof ArachnidRankName, "isArachnidRankName"))
                .throwWhenInvalid();
        ArachnidRankName rankName = (ArachnidRankName) subject.name();
        return rankName.rank().name();
    }

    /**
     * Answers null, counted at {@code WARN}, when the stored slugs name no arachnid subject (another domain, a
     * rank arachnids does not catalogue, a malformed name): the consumer of the null decides (J4).
     */
    @Override
    public @Nullable EntityRef resolve(String domain, String rank, String name) {
        MethodObserver methodObserver = observer.forMethod("resolve");
        if (methodObserver.arguments(i -> i
                .isTrue(ARACHNIDS.value().equals(domain), "isArachnidsDomain")
                .notBlank(rank, "rank")
                .enumValue(rank, LinealRank.class, "rank")
                .kebabFormat(name, "name"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        LinealRank linealRank = Enums.named(LinealRank.class, rank);
        if (methodObserver.state(s -> s
                .isTrue(linealRank, ArachnidRankName::isArachnidRank, "isArachnidRank"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        // ArachnidRankName is a sealed interface whose permits separately implement EntityName.
        return new EntityRef(ARACHNIDS, (EntityName) ArachnidRankName.of(name, linealRank));
    }
}
