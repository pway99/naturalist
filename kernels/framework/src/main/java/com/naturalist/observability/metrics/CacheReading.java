package com.naturalist.observability.metrics;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.MeterNames;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * One cache's reading: how many entries it holds, and for a snapshot cache how old its snapshot is and
 * how many builds failed in the window.
 *
 * @param cache         the cache's name
 * @param type          {@code snapshot} or {@code keyed}
 * @param entries       how many entries it holds; finite and not negative when valid
 * @param ageSeconds    seconds since the snapshot was built; null for a keyed cache or a snapshot not yet built
 * @param failedBuilds  builds that failed over the window; null for a keyed cache
 */
public record CacheReading(String cache, String type, Double entries, @Nullable Double ageSeconds,
                           @Nullable Double failedBuilds) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return (Constraints c) -> c
                .notBlank(cache, "cache")
                .isTrue(MeterNames.SNAPSHOT.equals(type) || MeterNames.KEYED.equals(type), "typeIsKnown")
                .atLeast(entries, 0.0, "entries")
                .isTrue(entries, v -> Double.isFinite(v), "entriesIsFinite")
                .atLeastOrNull(ageSeconds, 0.0, "ageSeconds")
                .atLeastOrNull(failedBuilds, 0.0, "failedBuilds")
                .isTrue(!MeterNames.KEYED.equals(type) || (ageSeconds == null && failedBuilds == null),
                        "keyedHasNoBuilds")
                .isTrue(!MeterNames.SNAPSHOT.equals(type) || failedBuilds != null, "snapshotCountsFailedBuilds");
    }
}
