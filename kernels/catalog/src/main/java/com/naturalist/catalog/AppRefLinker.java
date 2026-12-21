package com.naturalist.catalog;

import org.jspecify.annotations.Nullable;

/**
 * The naturalist app's own page for an entry (ADR-030), beside the console's {@link EntityRefLinker}. A domain's
 * rest-api module provides one for the entries the app has a page for; the API's graph links those there and every
 * other entry to the console. Deliberately not an {@link EntityRefLinker}, so the console's composite never sees it.
 */
public interface AppRefLinker {

    /** The app path for {@code ref} (under {@code /app/}), or null when the app has no page for it. */
    @Nullable
    String appLinkFor(EntityRef ref);
}
