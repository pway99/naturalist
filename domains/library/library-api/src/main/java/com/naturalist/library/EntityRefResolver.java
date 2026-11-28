package com.naturalist.library;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import org.jspecify.annotations.Nullable;

/**
 * Composition-root seam for translating a {@link CitationAssociation}'s cross-domain
 * {@link EntityRef} subject to and from its flat stored form.
 *
 * <p>A {@code CitationAssociation.subject} pairs a {@link com.naturalist.catalog.DomainId} with a
 * <em>typed</em> {@link com.naturalist.ddd.EntityName} (an {@code InsectOrderName}, an
 * {@code InsectFamilyName}, …). The persistence adapter stores that pair as three slug columns
 * ({@code subject_domain} / {@code subject_rank} / {@code subject_name}) and must reconstruct the
 * typed value on read — but reconstructing (and even reading the rank discriminator off) a typed
 * name needs the owning domain's factory, which the {@code library-repository-rdbms} module may not
 * import (the DAG confines it to library's own api + persistence + framework). This port injects that
 * knowledge from the one place allowed to hold it: the composition root, which depends on every
 * subject domain.
 *
 * <p>Both directions are declared because both need domain knowledge: the rank discriminator is
 * encoded in the concrete {@code EntityName} subtype, so it cannot be read generically on the write
 * path any more than the subtype can be rebuilt generically on the read path. The domain slug and the
 * name slug are read straight off the {@link EntityRef} by the adapter; only the rank passes through
 * {@link #rankOf}.
 *
 * <p>Implementations live in a subject domain's {@code *-core} (e.g. an insects resolver) or in the
 * app, and are registered as a {@code @DomainService} bean. The in-memory mock stack ships its own
 * api-only equivalents in {@code library-repository-test}, because the DAG puts a {@code *-core} out
 * of its reach.
 *
 * <h2>One resolver per subject domain, composed</h2>
 * An implementation answers for exactly one domain, which it names via {@link #domain()}. Serving
 * more than one subject domain is therefore a composite that dispatches on the domain slug — see
 * {@code CompositeEntityRefResolver} in the app and {@code CompositeEntityRefResolverMock} in
 * {@code library-repository-test}.
 *
 * <p>{@link #domain()} exists so that dispatch can be a map lookup. Without it a composite would
 * have to call each delegate and read its null (or catch its {@link #rankOf} refusal) to learn
 * whether the delegate recognised the ref — order-dependent, and on the write path exceptions as
 * control flow. It also
 * lets a composite reject two delegates claiming one slug at construction, the same
 * fail-fast-on-collision rule {@code CatalogAssembly} applies to {@code DomainId}s.
 */
public interface EntityRefResolver {

    /**
     * The one domain whose subject refs this resolver handles. A composite keys its delegates on
     * {@link DomainId#value()}, so two resolvers must never report the same slug.
     */
    DomainId domain();

    /**
     * The stored rank discriminator (e.g. {@code "ORDER"}, {@code "FAMILY"}) for a subject ref,
     * read from the concrete {@link com.naturalist.ddd.EntityName} subtype of {@code subject.name()}.
     *
     * This is the write path: a subject no registered domain owns cannot be stored, so an
     * implementation refuses it, counted, by throwing.
     *
     * @throws com.naturalist.exception.InvariantViolationException if no registered domain owns
     *         the subject's name type
     */
    String rankOf(EntityRef subject);

    /**
     * Reconstruct the typed subject {@link EntityRef} from its stored slugs.
     * <p>
     * This is the read path, and it never throws on what it reads: when {@code domain} or
     * {@code rank} names no registered domain or rank, or {@code name} is malformed, an
     * implementation counts it at {@code WARN} and answers null. The {@link CitationAssociation}
     * built around a null subject fails its own invariants, and its consumer decides what to do
     * (J4).
     *
     * @return the typed subject, or null when the slugs name none
     */
    @Nullable
    EntityRef resolve(String domain, String rank, String name);
}
