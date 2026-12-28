package com.naturalist.catalog;

import com.naturalist.ddd.EntityName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.CircuitBreaker;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.Timeout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Storage-independent inverse-direction routing shared by every {@link Catalog} adapter. */
public final class ReferenceRouting {

    public static final String CATALOG_FANOUT = "catalog.fanout";

    private static final Observer observer = Observer.forClass(ReferenceRouting.class);

    private final Map<Class<? extends EntityName>, List<EntityReferences<?>>> providersByType;
    private final Resilience resilience;

    public ReferenceRouting(List<EntityReferences<?>> providers, Resilience resilience) {
        observer.arguments("constructor", i -> i
                .notNull(providers, "providers")
                .noNullElements(providers, "providers")
                .notNull(resilience, "resilience"))
                .throwWhenInvalid();
        Map<Class<? extends EntityName>, List<EntityReferences<?>>> indexed = new LinkedHashMap<>();
        for (EntityReferences<?> p : providers) {
            indexed.computeIfAbsent(p.referenceType(), k -> new ArrayList<>()).add(p);
        }
        Map<Class<? extends EntityName>, List<EntityReferences<?>>> immutable = new LinkedHashMap<>();
        indexed.forEach((k, v) -> immutable.put(k, List.copyOf(v)));
        this.providersByType = Collections.unmodifiableMap(immutable);
        this.resilience = resilience;
    }

    public Set<DomainId> domainsReferencing(Class<? extends EntityName> referenceType) {
        if (observer.arguments("domainsReferencing", i -> i
                .notNull(referenceType, "referenceType"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Set.of();
        }
        return providersByType.getOrDefault(referenceType, List.of()).stream()
                .map(EntityReferences::domain).collect(Collectors.toUnmodifiableSet());
    }

    public Map<DomainId, List<EntityRef>> findReferencesTo(EntityName target) {
        if (observer.arguments("findReferencesTo", i -> i
                .entityName(target, "target"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Map.of();
        }
        List<EntityReferences<?>> handlers = providersByType.getOrDefault(target.getClass(), List.of());
        Timeout timeout = resilience.timeout(CATALOG_FANOUT);
        CircuitBreaker breaker = resilience.circuitBreaker(CATALOG_FANOUT);
        Map<DomainId, List<EntityRef>> grouped = new LinkedHashMap<>();
        for (EntityReferences<?> handler : handlers) {
            List<EntityRef> refs = invokeQuietly(handler, target, timeout, breaker);
            if (!refs.isEmpty()) grouped.computeIfAbsent(handler.domain(), k -> new ArrayList<>()).addAll(refs);
        }
        Map<DomainId, List<EntityRef>> immutable = new LinkedHashMap<>();
        grouped.forEach((k, v) -> immutable.put(k, List.copyOf(v)));
        return Collections.unmodifiableMap(immutable);
    }

    private static List<EntityRef> invokeQuietly(EntityReferences<?> h, EntityName t, Timeout timeout, CircuitBreaker breaker) {
        try {
            return breaker.execute(() -> timeout.execute(() -> invoke(h, t).toList()));
        } catch (RuntimeException e) {
            // one provider failing leaves its domain out of the answer; the others still answer
            observer.noticeError("invokeQuietly", "referencesTo", e, Handling.SWALLOWED);
            return List.of();
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Stream<EntityRef> invoke(EntityReferences<?> h, EntityName t) {
        return ((EntityReferences) h).referencesTo(h.referenceType().cast(t));
    }
}
