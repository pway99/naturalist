package com.naturalist.library;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Mock-stack {@link EntityRefResolver} that dispatches to a per-domain delegate on the subject's
 * domain slug. The in-memory counterpart of {@code CompositeEntityRefResolver} in the app, which
 * does the same over Spring-discovered beans.
 *
 * <h2>Keyed, not walked</h2>
 * Dispatch is a map lookup on {@link EntityRefResolver#domain()}, not a walk that tries each
 * delegate until one answers. A walk's answer depends on delegate order, which is exactly the
 * latent hazard {@code CompositeEntityRefLinker}'s javadoc flags about its own first-non-null
 * strategy; and on the write path a delegate refuses an unowned ref by throwing, so a walk there
 * would be using exceptions as control flow.
 *
 * <p>On the read path a domain no delegate claims is counted at {@code WARN} and answered with
 * null, the port's "names no subject"; on the write path ({@link #rankOf}) it is refused,
 * counted.
 *
 * <p>Two delegates claiming one slug is rejected at construction rather than silently resolved by
 * order. That mirrors {@code CatalogAssembly}, which fails fast when two {@code DomainId}s share a
 * {@link DomainId#value()}.
 *
 * <p>{@link #domain()} is unanswerable for a composite — it speaks for several domains — so a call
 * is a wiring defect, counted at {@code ERROR} and refused. Nothing composes a composite; if that
 * changes, the port needs a multi-domain shape rather than a lie here.
 */
final class CompositeEntityRefResolverMock implements EntityRefResolver {

    private static final Observer observer = Observer.forClass(CompositeEntityRefResolverMock.class);

    private final Map<String, EntityRefResolver> byDomainSlug;

    CompositeEntityRefResolverMock(List<EntityRefResolver> delegates) {
        MethodObserver methodObserver = observer.forMethod("constructor");
        methodObserver.arguments(i -> i
                .notEmpty(delegates, "delegates")
                .noNullElements(delegates, "delegatesNonNull"))
                .throwWhenInvalid();
        Map<String, EntityRefResolver> index = new LinkedHashMap<>();
        for (EntityRefResolver delegate : delegates) {
            DomainId domain = delegate.domain();
            methodObserver.state(i -> i.valueObject(domain, "delegateDomain")).throwWhenInvalid();
            String slug = domain.value();
            EntityRefResolver previous = index.put(slug, delegate);
            methodObserver.state(i -> i.isTrue(previous == null, "uniqueDomain")).throwWhenInvalid();
        }
        this.byDomainSlug = Map.copyOf(index);
    }

    @Override
    public DomainId domain() {
        // nothing should ask a composite for its one domain: a caller that does is a wiring defect, refused at ERROR
        observer.refused("domain", "singleDomain")
                .throwWhenInvalid(() -> new UnsupportedOperationException(
                        "A composite resolver speaks for several domains: "
                                + byDomainSlug.keySet()));
        return null; // unreachable: refused always fails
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
                .notBlank(domain, "domain")
                .notBlank(rank, "rank")
                .notBlank(name, "name"))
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
