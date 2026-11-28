package com.naturalist.usage;

import com.naturalist.observability.Level;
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

    /** The alert scope of a budget limit; a limit kind with no alert scope is refused, counted at WARN. */
    public static AlertScope scopeOf(LimitKind limitKind) {
        observer.arguments("scopeOf", i -> i
                .notNull(limitKind, "limitKind")
                .isTrue(limitKind == LimitKind.DAILY || limitKind == LimitKind.MONTHLY, "hasAlertScope"))
                .throwWhenInvalid(Level.WARN, () -> new IllegalArgumentException(
                        "No alert scope for limit kind: " + limitKind));
        return limitKind == LimitKind.DAILY ? AlertScope.DAILY : AlertScope.MONTHLY;
    }
}
