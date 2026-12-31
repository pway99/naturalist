package com.naturalist.clues;

import com.naturalist.catalog.GraphFocus;
import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

import java.util.List;
import java.util.function.Consumer;

/**
 * The clues of one entry.
 *
 * @param focus    the entry, as it was asked for ({@code insects/apis-mellifera})
 * @param clues    at most {@link #MOST}, in the order they are shown
 * @param complete false when the records could not be read; then having no clues says nothing about the entry
 */
public record Clues(GraphFocus focus, List<Clue> clues, Boolean complete) implements ReadModel {

    /** How many clues an entry has at most. */
    public static final int MOST = 3;

    private static final Observer observer = Observer.forClass(Clues.class);

    /** A missing list, or one with a missing clue, is held as an empty one, and counted at WARN. */
    public Clues {
        List<Clue> given = clues;
        clues = observer.arguments("constructor", i -> i
                .notNull(given, "clues")
                .noNullElements(given, "clues"))
                .observe(Level.WARN)
                .whenValid(() -> List.copyOf(given))
                .otherwise(List::of);
    }

    /** True unless records that could not be read are said to have given clues. */
    boolean noCluesUnlessComplete() {
        return !Boolean.FALSE.equals(complete) || clues.isEmpty();
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedValue(focus, "focus")
                .observableCollection(clues, "clues")
                .atMost(clues.size(), MOST, "atMostThree")
                .notNull(complete, "complete")
                .isTrue(noCluesUnlessComplete(), "noCluesUnlessComplete");
    }
}
