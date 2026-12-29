package com.naturalist.console.ecology;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ecology.journal.ParticipantRefCodec;
import com.naturalist.library.EntityRefResolver;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.Set;

/**
 * Production {@link ParticipantRefCodec}: the log stores a participant's reference the way the library stores a
 * citation's subject, so it asks the same composite of per-domain resolvers. The refusals (an unowned reference on
 * the write path) and the counted nulls (an unknown slug on the read path) are the resolver's, and pass through.
 *
 * <p>See {@link EcologyConfiguration} for when it loads: only when the {@code ecology-repository-test} jar is
 * absent from the classpath.
 */
class EcologyParticipantRefCodec implements ParticipantRefCodec {

    private static final Observer observer = Observer.forClass(EcologyParticipantRefCodec.class);

    private final EntityRefResolver resolver;
    private final Set<String> domains;

    /**
     * @param resolver the composite of the per-domain resolvers
     * @param domains  the slugs of the domains the resolver answers for
     */
    EcologyParticipantRefCodec(EntityRefResolver resolver, Set<String> domains) {
        this.resolver = resolver;
        this.domains = Set.copyOf(domains);
    }

    @Override
    public boolean supports(EntityRef ref) {
        if (observer.arguments("supports", i -> i.valueObject(ref, "ref")).observe(Level.WARN).isNotValid()) {
            return false;
        }
        return ref.domain() != null && domains.contains(ref.domain().value());
    }

    @Override
    public String rankOf(EntityRef ref) {
        observer.arguments("rankOf", i -> i
                .valueObject(ref, "ref"))
                .throwWhenInvalid();
        return resolver.rankOf(ref);
    }

    @Override
    public @Nullable EntityRef resolve(String domain, String rank, String name) {
        if (observer.arguments("resolve", i -> i
                .notBlank(domain, "domain")
                .notBlank(rank, "rank")
                .notBlank(name, "name"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return resolver.resolve(domain, rank, name);
    }
}
