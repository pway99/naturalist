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

    /** What the domains hold on the entries asked about; not complete when one of them could not answer. */
    private record Links(List<Relation> relations, boolean complete) {
    }

    /** As {@link Links}, for what the entries are. */
    private record Summaries(Map<EntityRef, NodeSummary> byRef, boolean complete) {

        private GraphNodeCollection nodesOf(Set<EntityRef> refs) {
            return GraphNodeCollection.of(refs.stream().map(ref -> new GraphNode(ref, byRef.get(ref))).toList());
        }
    }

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
        for (Relation relation : relationsFrom(Set.of(ref)).relations()) {
            if (relation.inheritedFrom() == null || relation.from().equals(ref)) return true;
        }
        return false;
    }

    /**
     * The entry, its neighbours and the links among them. A domain that fails or takes too long is left out and the
     * rest still answers, and then the neighbourhood is not {@link Neighbourhood#complete complete}.
     */
    public Neighbourhood around(EntityRef focus) {
        observer.arguments("around", i -> i.valueObject(focus, "focus")).throwWhenInvalid();

        List<Relation> kept = new ArrayList<>();
        Set<EntityRef> nodeSet = new LinkedHashSet<>();
        nodeSet.add(focus);
        Links links = relationsFrom(Set.of(focus));
        for (Relation relation : links.relations()) {
            if (relation.inheritedFrom() == null || relation.from().equals(focus)) {
                kept.add(relation);
                nodeSet.add(relation.from());
                nodeSet.add(relation.to());
            }
        }

        Set<EntityRef> others = new LinkedHashSet<>(nodeSet);
        others.remove(focus);
        boolean linksComplete = links.complete();
        if (!others.isEmpty()) {
            Links among = relationsFrom(others);
            linksComplete &= among.complete();
            for (Relation relation : among.relations()) {
                if (relation.inheritedFrom() == null && nodeSet.contains(relation.from()) && nodeSet.contains(relation.to())) {
                    kept.add(relation);
                }
            }
        }

        Summaries summaries = describeAll(nodeSet);
        return new Neighbourhood(focus, summaries.nodesOf(nodeSet), deduped(kept),
                linksComplete && summaries.complete());
    }

    /**
     * Every relation touching any of {@code refs}, one call per provider; an inherited relation is kept only when
     * it starts in the set. Relations are deduplicated on (from, kind, to). The nodes are both ends of every kept
     * relation, in the order the relations first name them; an end no domain describes is a node without summary.
     */
    public Surroundings touching(Set<EntityRef> refs) {
        observer.arguments("touching", i -> i.valueObjectCollection(refs, "refs")).throwWhenInvalid();
        if (refs.isEmpty()) return new Surroundings(GraphNodeCollection.empty(), RelationCollection.empty());

        RelationCollection relations = keptLinks(refs).relations();
        Set<EntityRef> nodeSet = new LinkedHashSet<>();
        relations.stream().forEach(relation -> {
            nodeSet.add(relation.from());
            nodeSet.add(relation.to());
        });
        return new Surroundings(describeAll(nodeSet).nodesOf(nodeSet), relations);
    }

    /**
     * The relations {@link #touching} keeps for {@code refs}, for a caller that does not need to know what their ends
     * are: no domain is asked to describe anything. A domain that fails or takes too long is left out, and then the
     * links are not {@link EntityLinks#complete complete}.
     */
    public EntityLinks linksTouching(Set<EntityRef> refs) {
        observer.arguments("linksTouching", i -> i.valueObjectCollection(refs, "refs")).throwWhenInvalid();
        if (refs.isEmpty()) return new EntityLinks(RelationCollection.empty(), true);
        return keptLinks(refs);
    }

    private EntityLinks keptLinks(Set<EntityRef> refs) {
        Links links = relationsFrom(Set.copyOf(refs));
        List<Relation> kept = new ArrayList<>();
        for (Relation relation : links.relations()) {
            if (relation.inheritedFrom() == null || refs.contains(relation.from())) {
                kept.add(relation);
            }
        }
        return new EntityLinks(deduped(kept), links.complete());
    }

    /** The summary of each of {@code refs} some domain describes, one call per domain; an undescribed ref is absent. */
    public Map<EntityRef, NodeSummary> describe(Set<EntityRef> refs) {
        observer.arguments("describe", i -> i.valueObjectCollection(refs, "refs")).throwWhenInvalid();
        if (refs.isEmpty()) return Map.of();
        return describeAll(refs).byRef();
    }

    private static RelationCollection deduped(List<Relation> relations) {
        Map<List<Object>, Relation> deduped = new LinkedHashMap<>();
        for (Relation relation : relations) {
            deduped.putIfAbsent(List.of(relation.from(), relation.kind(), relation.to()), relation);
        }
        return RelationCollection.of(deduped.values());
    }

    private Links relationsFrom(Set<EntityRef> refs) {
        List<Relation> all = new ArrayList<>();
        boolean complete = true;
        for (EntityRelations provider : providers) {
            List<Relation> answer = invokeQuietly("relationsTouching", () -> provider.relationsTouching(refs).toList());
            if (answer == null) {
                complete = false;
                continue;
            }
            // a provider's broken link is counted and left out; the rest of its answer still draws
            answer.stream()
                    .filter(observer.validState("relationsFrom", Level.WARN, (s, relation) -> s.valueObject(relation, "relation")))
                    .forEach(all::add);
        }
        return new Links(all, complete);
    }

    private Summaries describeAll(Set<EntityRef> nodeSet) {
        Map<String, Set<EntityRef>> byDomain = new LinkedHashMap<>();
        for (EntityRef ref : nodeSet) {
            byDomain.computeIfAbsent(ref.domain().value(), k -> new LinkedHashSet<>()).add(ref);
        }
        Map<EntityRef, NodeSummary> summaries = new LinkedHashMap<>();
        boolean complete = true;
        for (EntityRelations provider : providers) {
            Set<EntityRef> owned = byDomain.get(provider.domain().value());
            if (owned == null) continue;
            List<NodeSummary> answer = invokeQuietly("describe", () -> provider.describe(owned).toList());
            if (answer == null) {
                complete = false;
                continue;
            }
            answer.stream()
                    .filter(observer.validState("describeAll", Level.WARN, (s, summary) -> s
                            .valueObject(summary, "summary")
                            .whenNotNull(summary, c -> c.isTrue(owned.contains(summary.ref()), "summaryAsked"))))
                    .forEach(summary -> summaries.putIfAbsent(summary.ref(), summary));
        }
        return new Summaries(summaries, complete);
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
