package com.naturalist.usage;

import com.naturalist.observability.Observer;

public final class UsagePolicy {

    private static final Observer observer = Observer.forClass(UsagePolicy.class);

    private UsagePolicy() {
    }

    public static int warningThreshold(Integer limit, Integer warningPercent) {
        observer.arguments("warningThreshold", i -> i
                .atLeast(limit, 0, "limit")
                .inRange(warningPercent, 0, 100, "warningPercent"))
                .throwWhenInvalid();
        return (int) Math.ceil(limit * (double) warningPercent / 100);
    }

    public static String alertMessage(AlertScope scope, AlertKind kind, Integer used, Integer limit) {
        observer.arguments("alertMessage", i -> i
                .notNull(scope, "scope")
                .notNull(kind, "kind")
                .atLeast(used, 0, "used")
                .atLeast(limit, 0, "limit"))
                .throwWhenInvalid();
        return "%s identification budget %s: %d/%d used".formatted(scope.name().toLowerCase(), kind, used, limit);
    }
}
