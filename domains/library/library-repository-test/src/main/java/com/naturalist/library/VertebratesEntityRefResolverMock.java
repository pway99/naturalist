package com.naturalist.library;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.Enums;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinealRank;
import com.naturalist.vertebrates.VertebrateRankName;
import com.naturalist.vertebrates.VertebratesDomain;
import org.jspecify.annotations.Nullable;

/**
 * In-memory {@link EntityRefResolver} for vertebrate-side citation subjects: the mock-stack counterpart of the
 * resolver in {@code vertebrates-core}, which DAG rule 2 puts out of this module's reach, as
 * {@link PlantsEntityRefResolverMock} is for plants.
 *
 * <p>Four ranks, no subspecies: a stored {@code SUBSPECIES} row resolves to null here, counted at {@code WARN}.
 */
final class VertebratesEntityRefResolverMock implements EntityRefResolver {

    private static final Observer observer = Observer.forClass(VertebratesEntityRefResolverMock.class);

    private static final VertebratesDomain VERTEBRATES = new VertebratesDomain();

    @Override
    public DomainId domain() {
        return VERTEBRATES;
    }

    @Override
    public String rankOf(EntityRef subject) {
        observer.arguments("rankOf", i -> i
                .valueObject(subject, "subject")
                .isTrue(subject, s -> s.name() instanceof VertebrateRankName, "isVertebrateRankName"))
                .throwWhenInvalid();
        return ((VertebrateRankName) subject.name()).rank().name();
    }

    @Override
    public @Nullable EntityRef resolve(String domain, String rank, String name) {
        MethodObserver methodObserver = observer.forMethod("resolve");
        if (methodObserver.arguments(i -> i
                .isTrue(VERTEBRATES.value().equals(domain), "vertebratesDomain")
                .notBlank(rank, "rank")
                .enumValue(rank, LinealRank.class, "rank")
                .kebabFormat(name, "name"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        LinealRank linealRank = Enums.named(LinealRank.class, rank);
        if (methodObserver.state(s -> s
                .isTrue(linealRank, VertebrateRankName::isVertebrateRank, "vertebrateRank"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        // VertebrateRankName is a sealed interface whose permits separately implement EntityName —
        // the conversion needs an explicit cast rather than a plain return.
        return new EntityRef(VERTEBRATES, (EntityName) VertebrateRankName.of(name, linealRank));
    }
}
