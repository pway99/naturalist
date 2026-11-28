package com.naturalist.authority;

import com.naturalist.ddd.ValueObject;
import com.naturalist.ddd.WebAddress;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * A deep-link pointer into an external authority's catalogue for some
 * subject. Carries its own {@link AuthoritySource} so it is
 * self-describing once stored or passed around. The {@code url} is a
 * fully resolvable deep-link, precomputed by the producing client.
 * <p>
 * The {@code url} is a {@link WebAddress}, which never throws: a malformed
 * address read from storage or suggested by a model is carried, and these
 * invariants count it where the reference is observed.
 */
public record AuthorityReference(AuthoritySource source, WebAddress url) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(source, "source")
                .webAddress(url, "url");
    }
}
