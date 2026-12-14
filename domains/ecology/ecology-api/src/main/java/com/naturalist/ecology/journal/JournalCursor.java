package com.naturalist.ecology.journal;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.time.Instant;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * A position in the newest-first order of a naturalist's whole journal: the instant of the last entry shown and its id,
 * which breaks a tie between entries of the same instant. Entries are ordered newest first and, at one instant, by
 * id ascending (as bytes), whatever their kind, so every entry has exactly one place and a page boundary never
 * repeats or skips one. The id is a position only: it names no entry.
 *
 * @param at       the instant of the last entry shown
 * @param tieBreak the id value of that entry
 */
public record JournalCursor(Instant at, UUID tieBreak) implements ValueObject {

    private static final Observer observer = Observer.forClass(JournalCursor.class);

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(at, "at")
                .notNull(tieBreak, "tieBreak")
                .whenNotNull(tieBreak, c -> c.isTrue(tieBreak.version() == 7, "tieBreakIsVersion7"));
    }

    /** Whether an entry of that instant and id comes after this position, that is, is older than it. */
    public boolean admits(Instant entryAt, UUID entryId) {
        MethodObserver methodObserver = observer.forMethod("admits");
        methodObserver.arguments(i -> i
                .notNull(entryAt, "entryAt")
                .notNull(entryId, "entryId"))
                .throwWhenInvalid();
        methodObserver.state(i -> i
                .notNull(at, "at")
                .notNull(tieBreak, "tieBreak"))
                .throwWhenInvalid();
        int byInstant = entryAt.compareTo(at);
        if (byInstant != 0) {
            return byInstant < 0;
        }
        return entryId.toString().compareTo(tieBreak.toString()) > 0;
    }
}
