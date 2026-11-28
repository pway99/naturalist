package com.naturalist.insects;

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
 * Production {@link EntityRefResolver} for insect-side citation subjects — the composition-root
 * equivalent of the reconstruction the library mock does inline (it may import insects; the
 * {@code library-repository-rdbms} adapter may not). Registered as a {@code @DomainService} bean so
 * the app auto-wires it into {@code CitationAssociationEntityRepositoryRdbms}.
 *
 * <p>This answers for insects alone, and says so via {@link #domain()}. A second subject domain
 * ({@code PlantsEntityRefResolver}) now sits beside it, and
 * {@code CompositeEntityRefResolver} in the app dispatches between them on the domain slug — the
 * per-domain-fragment-behind-a-composite shape this class's javadoc anticipated, keyed by slug
 * rather than walking delegates like {@code EntityRefLinker} does.
 *
 * <p>The rank discriminator lives in the concrete {@link InsectRankName} permit, so both directions
 * dispatch on it: {@link #rankOf} reads {@code rank()} off the typed name, {@link #resolve} rebuilds
 * the permit via {@link InsectRankName#of(String, LinealRank)}.
 *
 * <p>{@link #resolve} answers null, counted at {@code WARN}, when the stored slugs name no insect
 * subject (another domain, a rank insects does not catalogue, a malformed name): the association
 * carrying the null subject fails its own invariants, and its consumer decides (J4).
 * {@link #rankOf} is the write path and refuses an unowned subject, counted.
 */
@DomainService
public final class InsectsEntityRefResolver implements EntityRefResolver {

    private static final Observer observer = Observer.forClass(InsectsEntityRefResolver.class);

    private static final InsectsDomain INSECTS = new InsectsDomain();

    @Override
    public DomainId domain() {
        return INSECTS;
    }

    @Override
    public String rankOf(EntityRef subject) {
        observer.arguments("rankOf", i -> i
                .valueObject(subject, "subject")
                .isTrue(isInsectRankName(subject), "insectRankName"))
                .throwWhenInvalid();
        return ((InsectRankName) subject.name()).rank().name();
    }

    @Override
    public @Nullable EntityRef resolve(String domain, String rank, String name) {
        MethodObserver methodObserver = observer.forMethod("resolve");
        if (methodObserver.arguments(i -> i
                .isTrue(INSECTS.value().equals(domain), "insectsDomain")
                .notBlank(rank, "rank")
                .enumValue(rank, LinealRank.class, "rank")
                .kebabFormat(name, "name"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        LinealRank linealRank = Enums.named(LinealRank.class, rank);
        if (methodObserver.state(s -> s
                .isTrue(linealRank, InsectRankName::isInsectRank, "insectRank"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        // InsectRankName is a sealed interface whose permits separately implement EntityName —
        // the conversion needs an explicit cast rather than a plain return.
        return new EntityRef(INSECTS, (EntityName) InsectRankName.of(name, linealRank));
    }

    /** Whether {@code subject} names an insect rank; a null subject or name does not. */
    private static boolean isInsectRankName(EntityRef subject) {
        return subject != null && subject.name() instanceof InsectRankName;
    }
}
