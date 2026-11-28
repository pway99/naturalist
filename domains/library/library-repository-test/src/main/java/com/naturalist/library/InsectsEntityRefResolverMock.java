package com.naturalist.library;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.Enums;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.insects.InsectRankName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.taxonomy.LinealRank;
import org.jspecify.annotations.Nullable;

/**
 * In-memory {@link EntityRefResolver} for insect-side citation subjects — the
 * mock-stack counterpart of {@code InsectsEntityRefResolver} in
 * {@code insects-core}.
 *
 * <h2>Why two implementations exist</h2>
 * The DAG puts them out of each other's reach. The production resolver is a
 * {@code @DomainService} in {@code insects-core}, and rule 2 confines a core to
 * another domain's <em>api</em> — so {@code library-repository-test} cannot
 * import it. This one is the api-only equivalent: {@code InsectRankName} comes
 * from {@code identifiers}, and {@code InsectsDomain} from {@code insects-api}.
 *
 * <h2>Why the insects-api dependency stays</h2>
 * It is irreducible while {@code DomainId} remains an open interface with no
 * generic implementation — by design: "the kernel knows the names of no
 * domains." Rebuilding a typed {@link EntityRef} has to name a concrete
 * {@code DomainId}, and the only one for insect subjects lives in
 * {@code insects-api}.
 *
 * <p>What moving behind the port bought is confinement, not removal: that
 * knowledge now sits in this one class instead of inline in
 * {@link CitationAssociationJson}, where it had made library's catalog file
 * insects-only. A second subject domain becomes a sibling resolver (or a
 * composite over several), with no edit to library's serialization.
 */
final class InsectsEntityRefResolverMock implements EntityRefResolver {

    private static final Observer observer = Observer.forClass(InsectsEntityRefResolverMock.class);

    private static final InsectsDomain INSECTS = new InsectsDomain();

    @Override
    public DomainId domain() {
        return INSECTS;
    }

    @Override
    public String rankOf(EntityRef subject) {
        observer.arguments("rankOf", i -> i
                .valueObject(subject, "subject")
                .isTrue(subject, s -> s.name() instanceof InsectRankName, "isInsectRankName"))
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
        // InsectRankName is a sealed interface whose permits separately implement
        // EntityName - the conversion needs an explicit cast rather than a plain return.
        return new EntityRef(INSECTS, (EntityName) InsectRankName.of(name, linealRank));
    }
}
