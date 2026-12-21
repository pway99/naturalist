package com.naturalist.ddd;

import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observable;
import com.naturalist.observability.Observer;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Abstract base for keyed domain collections. Extends {@link BehavioralCollection}
 * with a secondary index that maps each element to a key, enabling grouped lookup
 * without raw {@code Map} types at the port boundary.
 *
 * <p>Two construction modes:
 * <ul>
 *   <li><b>Element-derived grouping</b> — a key extractor groups elements automatically.
 *       Use when the grouping key is a field on the element itself.</li>
 *   <li><b>Pre-computed grouping</b> — the caller supplies the mapping. Use when the
 *       grouping key is derived externally (e.g. hierarchical ancestor lookup).</li>
 * </ul>
 *
 * <p>{@link #elementsForKey(Object)} is {@code protected} — domain subclasses wrap it
 * in a typed method returning their own {@link BehavioralCollection} subclass.
 *
 * @param <K> the key type for the index
 * @param <V> the element type; must implement {@link Observable}
 */
public abstract class BehavioralMap<K, V extends Observable> extends BehavioralCollection<V> {

    private final Map<K, List<V>> index;

    /**
     * Element-derived grouping. Each element is assigned to a key via {@code keyExtractor}.
     * Never throws: a null extractor builds an empty index, and an element whose key is null
     * stays in the flat list but under no key. Both are counted at {@code WARN}.
     */
    protected BehavioralMap(Collection<V> elements, Function<V, K> keyExtractor) {
        super(elements);
        MethodObserver methodObserver = observer().forMethod("constructor");
        this.index = methodObserver.arguments(i -> i
                .notNull(keyExtractor, "keyExtractor"))
                .observe(Level.WARN)
                .whenValid(() -> groupedBy(keyExtractor))
                .otherwise(Map::of);
        methodObserver.state(i -> i.isFalse(hasNullKey(keyExtractor), "hasNullKey"))
                .observe(Level.WARN);
    }

    private Map<K, List<V>> groupedBy(Function<V, K> keyExtractor) {
        return stream()
                .filter(e -> keyExtractor.apply(e) != null)
                .collect(Collectors.groupingBy(keyExtractor,
                        Collectors.toUnmodifiableList()));
    }

    /**
     * Pre-computed grouping. The caller supplies the key-to-elements mapping; the flat
     * list is derived by flattening all values. Never throws: a group under a null key and a
     * null group are left out of both the flat list and the index, each counted at
     * {@code WARN}; a null map and null elements are counted by the base constructor.
     */
    protected BehavioralMap(Map<K, ? extends Collection<V>> groups) {
        super(flatten(groups));
        observer().arguments("constructor", i -> i
                .isFalse(containsNullKey(groups), "containsNullKey")
                .isFalse(containsNullGroup(groups), "containsNullGroup"))
                .observe(Level.WARN);
        this.index = groups == null
                ? Map.of()
                : groups.entrySet().stream()
                .filter(BehavioralMap::keptGroup)
                .collect(Collectors.toUnmodifiableMap(
                        Map.Entry::getKey,
                        e -> e.getValue().stream().filter(Objects::nonNull).toList()));
    }

    private boolean hasNullKey(Function<V, K> keyExtractor) {
        return keyExtractor != null && stream().anyMatch(e -> keyExtractor.apply(e) == null);
    }

    private static boolean containsNullKey(Map<?, ?> groups) {
        return groups != null && groups.keySet().stream().anyMatch(Objects::isNull);
    }

    private static boolean containsNullGroup(Map<?, ?> groups) {
        return groups != null && groups.values().stream().anyMatch(Objects::isNull);
    }

    private static boolean keptGroup(Map.Entry<?, ? extends Collection<?>> group) {
        return group.getKey() != null && group.getValue() != null;
    }

    /**
     * The flat list the base constructor observes: the groups this map keeps, flattened.
     * Null elements pass through so the base counts them before leaving them out.
     */
    private static <K, V> List<V> flatten(Map<K, ? extends Collection<V>> groups) {
        if (groups == null) {
            return null;
        }
        return groups.entrySet().stream()
                .filter(BehavioralMap::keptGroup)
                .flatMap(e -> e.getValue().stream())
                .toList();
    }

    /**
     * Returns the elements grouped under {@code key}, or an empty list if the key is
     * absent. Observes the argument — a null key emits a warning metric via
     * {@link Observer#arguments} with {@code .observe()} (no throw) and returns empty.
     */
    protected List<V> elementsForKey(K key) {
        return observer().arguments("elementsForKey", i -> i
                .notNull(key, "key"))
                .observe(Level.WARN)
                .whenValid(() -> index.getOrDefault(key, List.of()))
                .otherwise(List::of);
    }

    public boolean hasKey(K key) {
        return key != null && index.containsKey(key);
    }

    public Set<K> keys() {
        return Collections.unmodifiableSet(index.keySet());
    }
}
