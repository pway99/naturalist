package com.naturalist.observability;

import java.util.AbstractSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The constraints of one observation, each once, in the order they were found. Two constraints are the same when they
 * are equal, as in any set, but only the name is hashed: a constraint holds the object it checks, and that object's own
 * hash covers everything below it, so hashing constraints would hash the whole observed graph again at every level.
 */
final class ConstraintSet extends AbstractSet<Constraint<?>> {

    private final Set<Entry> entries = new LinkedHashSet<>();

    /** Every constraint declared, and every one below it, named by its path below {@code prefix}. */
    static ConstraintSet walked(List<Constraint<?>> declared, String prefix) {
        ConstraintSet found = new ConstraintSet();
        ConstraintCollection.walk(declared, prefix, constraint -> true, found::add);
        return found;
    }

    @Override
    public boolean add(Constraint<?> constraint) {
        return entries.add(new Entry(constraint));
    }

    @Override
    public boolean contains(Object o) {
        return o instanceof Constraint<?> constraint && entries.contains(new Entry(constraint));
    }

    @Override
    public Iterator<Constraint<?>> iterator() {
        Iterator<Entry> each = entries.iterator();
        return new Iterator<>() {
            @Override
            public boolean hasNext() {
                return each.hasNext();
            }

            @Override
            public Constraint<?> next() {
                return each.next().constraint();
            }
        };
    }

    @Override
    public int size() {
        return entries.size();
    }

    private record Entry(Constraint<?> constraint) {
        @Override
        public int hashCode() {
            return constraint.name().hashCode();
        }
    }
}
