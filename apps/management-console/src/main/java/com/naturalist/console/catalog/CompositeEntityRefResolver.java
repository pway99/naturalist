package com.naturalist.console.catalog;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.library.EntityRefResolver;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * App-shell composite that routes a {@code CitationAssociation} subject ref to the
 * per-domain {@link EntityRefResolver} that owns it, keyed on the domain slug. Sibling of
 * {@link CompositeEntityRefLinker}; the mock stack's equivalent is
 * {@code CompositeEntityRefResolverMock} in {@code library-repository-test}.
 *
 * <h2>Keyed, not walked — unlike the linker beside it</h2>
 * {@link CompositeEntityRefLinker} walks its delegates and takes the first non-null. Walking here
 * would make the answer depend on component-scan order — the hazard the linker's own javadoc
 * calls out — and on the write path, where a delegate refuses an unowned ref by throwing, it would
 * mean exceptions as control flow. {@link EntityRefResolver#domain()} exists so this can be a map
 * lookup instead, and so two delegates claiming one slug are caught here rather than silently
 * resolved by scan order.
 *
 * <p>On the read path ({@link #resolve}) a domain no delegate claims is counted at {@code WARN}
 * and answered with null, the port's "names no subject"; on the write path ({@link #rankOf}) it
 * is refused, counted.
 *
 * <h2>Why an empty delegate list is accepted</h2>
 * Under the {@code mock-data} profile the {@code @DomainService} scan is excluded, so no
 * per-domain resolver bean is registered and Spring injects an empty list. Throwing at
 * construction would fail context startup for every console {@code @SpringBootTest} — the
 * failure mode a factory-backed {@code @DomainService} has caused twice before. An empty
 * composite therefore constructs fine, and only use shows the absence: a read counts the
 * unclaimed domain and answers null, a write refuses it. The absence is a wiring fact, not a
 * usage error, until used.
 */
@Component
@Primary
public class CompositeEntityRefResolver implements EntityRefResolver {

    private static final Observer observer = Observer.forClass(CompositeEntityRefResolver.class);

    private final Map<String, EntityRefResolver> byDomainSlug;

    CompositeEntityRefResolver(List<EntityRefResolver> delegates) {
        Map<String, EntityRefResolver> index = new LinkedHashMap<>();
        Objects.requireNonNull(delegates, "delegates");
        for (EntityRefResolver delegate : delegates) {
            if (delegate == this) {
                continue;
            }
            String slug = delegate.domain().value();
            EntityRefResolver previous = index.put(slug, delegate);
            if (previous != null) {
                throw new IllegalStateException(
                        "Two resolvers claim the citation subject domain '" + slug + "': "
                                + previous.getClass().getName() + " and "
                                + delegate.getClass().getName());
            }
        }
        this.byDomainSlug = Map.copyOf(index);
    }

    @Override
    public DomainId domain() {
        // nothing should ask a composite for its one domain; a caller that does is counted, then refused
        observer.state("domain", s -> s.isTrue(false, "singleDomain")).observe(Level.WARN);
        throw new UnsupportedOperationException(
                "A composite resolver speaks for several domains: " + byDomainSlug.keySet());
    }

    @Override
    public String rankOf(EntityRef subject) {
        MethodObserver methodObserver = observer.forMethod("rankOf");
        methodObserver.arguments(i -> i
                .valueObject(subject, "subject"))
                .throwWhenInvalid();
        methodObserver.state(s -> s
                .isTrue(subject, this::ownsDomainOf, "knownDomain"))
                .throwWhenInvalid();
        return byDomainSlug.get(subject.domain().value()).rankOf(subject);
    }

    @Override
    public @Nullable EntityRef resolve(String domain, String rank, String name) {
        MethodObserver methodObserver = observer.forMethod("resolve");
        if (methodObserver.arguments(i -> i
                .notBlank(domain, "domain"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        if (methodObserver.state(s -> s
                .isTrue(domain, byDomainSlug::containsKey, "knownDomain"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return byDomainSlug.get(domain).resolve(domain, rank, name);
    }

    /** Whether a delegate claims the subject's domain; a subject without a domain has none. */
    private boolean ownsDomainOf(EntityRef subject) {
        return subject.domain() != null && byDomainSlug.containsKey(subject.domain().value());
    }
}
