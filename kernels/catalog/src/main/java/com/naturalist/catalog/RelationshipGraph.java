package com.naturalist.catalog;

import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.CircuitBreaker;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.Timeout;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/** The one-hop neighbourhood of an entry across every domain that contributes {@link EntityRelations}. */
public final class RelationshipGraph {

    public static final String GRAPH_FANOUT = "catalog.fanout";

    private static final Observer observer = Observer.forClass(RelationshipGraph.class);

    private final List<EntityRelations> providers;
    private final Resilience resilience;

    public RelationshipGraph(List<EntityRelations> providers, Resilience resilience) {
        observer.arguments("constructor", i -> i
                .notNull(providers, "providers")
                .notNull(resilience, "resilience")).throwWhenInvalid();
        this.providers = List.copyOf(providers);
        this.resilience = resilience;
    }

    /**
     * The domain's catalogued entry named by slug or, when it holds none, the uncatalogued entry it names that some
     * link touches, so a naturalist can centre on what is not catalogued yet. Empty when the domain is unknown, the
     * slug is blank, or the slug names nothing either way.
     */
    public Optional<EntityRef> resolve(String domainSlug, String slug) {
        if (observer.arguments("resolve", i -> i
                .notNull(domainSlug, "domainSlug")
                .notBlank(slug, "slug"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Optional.empty();
        }
        for (EntityRelations provider : providers) {
            if (provider.domain().value().equals(domainSlug)) {
                // a provider that throws, or breaks its contract with a null Optional, is counted in invokeQuietly
                EntityRef resolved = invokeQuietly("resolve", () -> provider.resolve(slug).orElse(null));
                if (resolved != null) return Optional.of(resolved);
                EntityRef named = invokeQuietly("named", () -> provider.named(slug).orElse(null));
                return named != null && touched(named) ? Optional.of(named) : Optional.empty();
            }
        }
        return Optional.empty();
    }

    /** Whether a link of its own, not one inherited from elsewhere, touches {@code ref}; as {@link #around} keeps them. */
    private boolean touched(EntityRef ref) {
        for (Relation relation : relationsFrom(Set.of(ref))) {
            if (relation.inheritedFrom() == null || relation.from().equals(ref)) return true;
        }
        return false;
    }

    public Neighbourhood around(EntityRef focus) {
        observer.arguments("around", i -> i.valueObject(focus, "focus")).throwWhenInvalid();

        List<Relation> kept = new ArrayList<>();
        Set<EntityRef> nodeSet = new LinkedHashSet<>();
        nodeSet.add(focus);
        for (Relation relation : relationsFrom(Set.of(focus))) {
            if (relation.inheritedFrom() == null || relation.from().equals(focus)) {
                kept.add(relation);
                nodeSet.add(relation.from());
                nodeSet.add(relation.to());
            }
        }

        Set<EntityRef> others = new LinkedHashSet<>(nodeSet);
        others.remove(focus);
        if (!others.isEmpty()) {
            for (Relation relation : relationsFrom(others)) {
                if (relation.inheritedFrom() == null && nodeSet.contains(relation.from()) && nodeSet.contains(relation.to())) {
                    kept.add(relation);
                }
            }
        }

        return new Neighbourhood(focus, nodesOf(nodeSet), deduped(kept));
    }

    /**
     * Every relation touching any of {@code refs}, one call per provider; an inherited relation is kept only when
     * it starts in the set. Relations are deduplicated on (from, label, to). The nodes are both ends of every kept
     * relation, in the order the relations first name them; an end no domain describes is a node without summary.
     */
    public Surroundings touching(Set<EntityRef> refs) {
        observer.arguments("touching", i -> i.valueObjectCollection(refs, "refs")).throwWhenInvalid();
        if (refs.isEmpty()) return new Surroundings(GraphNodeCollection.empty(), RelationCollection.empty());

        List<Relation> kept = new ArrayList<>();
        for (Relation relation : relationsFrom(Set.copyOf(refs))) {
            if (relation.inheritedFrom() == null || refs.contains(relation.from())) {
                kept.add(relation);
            }
        }
        RelationCollection relations = deduped(kept);
        Set<EntityRef> nodeSet = new LinkedHashSet<>();
        relations.stream().forEach(relation -> {
            nodeSet.add(relation.from());
            nodeSet.add(relation.to());
        });
        return new Surroundings(nodesOf(nodeSet), relations);
    }

    /** The summary of each of {@code refs} some domain describes, one call per domain; an undescribed ref is absent. */
    public Map<EntityRef, NodeSummary> describe(Set<EntityRef> refs) {
        observer.arguments("describe", i -> i.valueObjectCollection(refs, "refs")).throwWhenInvalid();
        if (refs.isEmpty()) return Map.of();
        return describeAll(refs);
    }

    private static RelationCollection deduped(List<Relation> relations) {
        Map<List<Object>, Relation> deduped = new LinkedHashMap<>();
        for (Relation relation : relations) {
            deduped.putIfAbsent(List.of(relation.from(), relation.label(), relation.to()), relation);
        }
        return RelationCollection.of(deduped.values());
    }

    private GraphNodeCollection nodesOf(Set<EntityRef> nodeSet) {
        Map<EntityRef, NodeSummary> summaries = describeAll(nodeSet);
        List<GraphNode> nodes = new ArrayList<>();
        for (EntityRef ref : nodeSet) {
            nodes.add(new GraphNode(ref, summaries.get(ref)));
        }
        return GraphNodeCollection.of(nodes);
    }

    private List<Relation> relationsFrom(Set<EntityRef> refs) {
        List<Relation> all = new ArrayList<>();
        for (EntityRelations provider : providers) {
            List<Relation> answer = invokeQuietly("relationsTouching", () -> provider.relationsTouching(refs).toList());
            if (answer == null) continue;
            // a provider's broken link is counted and left out; the rest of its answer still draws
            answer.stream()
                    .filter(observer.validState("relationsFrom", Level.WARN, (s, relation) -> s.valueObject(relation, "relation")))
                    .forEach(all::add);
        }
        return all;
    }

    private Map<EntityRef, NodeSummary> describeAll(Set<EntityRef> nodeSet) {
        Map<String, Set<EntityRef>> byDomain = new LinkedHashMap<>();
        for (EntityRef ref : nodeSet) {
            byDomain.computeIfAbsent(ref.domain().value(), k -> new LinkedHashSet<>()).add(ref);
        }
        Map<EntityRef, NodeSummary> summaries = new LinkedHashMap<>();
        for (EntityRelations provider : providers) {
            Set<EntityRef> owned = byDomain.get(provider.domain().value());
            if (owned == null) continue;
            List<NodeSummary> answer = invokeQuietly("describe", () -> provider.describe(owned).toList());
            if (answer == null) continue;
            answer.stream()
                    .filter(observer.validState("describeAll", Level.WARN, (s, summary) -> s
                            .valueObject(summary, "summary")
                            .whenNotNull(summary, c -> c.isTrue(owned.contains(summary.ref()), "summaryAsked"))))
                    .forEach(summary -> summaries.putIfAbsent(summary.ref(), summary));
        }
        return summaries;
    }

    /** A throwing provider is noticed and contributes nothing (null); the others still answer. */
    private <T> T invokeQuietly(String operation, Supplier<T> call) {
        Timeout timeout = resilience.timeout(GRAPH_FANOUT);
        CircuitBreaker breaker = resilience.circuitBreaker(GRAPH_FANOUT);
        try {
            return breaker.execute(() -> timeout.execute(call::get));
        } catch (RuntimeException e) {
            observer.noticeError("invokeQuietly", operation, e, Handling.SWALLOWED);
            return null;
        }
    }
}
