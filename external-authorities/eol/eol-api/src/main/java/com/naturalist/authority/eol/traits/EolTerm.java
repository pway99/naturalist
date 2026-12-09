package com.naturalist.authority.eol.traits;

import com.naturalist.ddd.NamedEntity;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A TraitBank term: a predicate, a value, a unit, a metadata predicate, or a person. Its {@code uri} is the
 * reference everything uses; its {@code name} is the URI's hash ({@link EolTermName#forUri}). {@code label} is
 * terms.csv's {@code name}; {@code parents} are the broader terms (a term can have several, e.g. an ecoregion's
 * biome and continent).
 * <p>
 * {@code parents} is copied unmodifiable on construction, and null becomes empty.
 */
public record EolTerm(
        EolTermName name,
        EolTermUri uri,
        @Nullable String label,
        @Nullable Kind kind,
        Set<EolTermUri> parents
) implements NamedEntity<EolTermName> {

    public EolTerm {
        parents = parents == null ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(parents));
    }

    /** True when the name is the one {@link EolTermName#forUri} gives the URI; false for an invalid URI. */
    boolean nameMatchesUri() {
        return name != null && uri != null && uri.isValid() && name.equals(EolTermName.forUri(uri));
    }

    /** True when every parent is a valid URI (and none is null); the constructor makes {@code parents} non-null. */
    private boolean validParents() {
        return parents.stream().allMatch(parent -> parent != null && parent.isValid());
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .namedValue(uri, "uri")
                .isTrue(nameMatchesUri(), "nameMatchesUri")
                .isTrue(validParents(), "parents");
    }

    /** What a term is used as; blank on a few terms. */
    public enum Kind {
        MEASUREMENT,
        ASSOCIATION,
        VALUE,
        METADATA
    }
}
