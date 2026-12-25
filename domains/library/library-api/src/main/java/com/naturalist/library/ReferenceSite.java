package com.naturalist.library;

import com.naturalist.ddd.Entity;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * A site the administrator lets a model's suggested reference page point to, its subdomains included. A page anywhere
 * else is never cited: the suggestion comes from a reply to a photo and words anyone may have written.
 */
public record ReferenceSite(ReferenceSiteId id, ReferenceSiteHost host) implements Entity<ReferenceSiteId> {

    /** A new site for {@code host}. */
    public static ReferenceSite of(ReferenceSiteHost host) {
        return new ReferenceSite(ReferenceSiteId.create(), host);
    }

    public ReferenceSite withHost(ReferenceSiteHost value) {
        return new ReferenceSite(id, value);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .namedValue(host, "host");
    }
}
