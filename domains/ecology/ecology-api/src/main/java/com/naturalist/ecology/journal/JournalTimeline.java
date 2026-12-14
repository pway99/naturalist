package com.naturalist.ecology.journal;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/**
 * One page of a naturalist's whole journal: sightings, stakeouts and stories together, newest first.
 *
 * @param entries the page's entries, in the journal's order ({@link JournalEntry#NEWEST_FIRST})
 * @param older   the cursor of the next older page, the position of the page's last entry; null when there is none
 */
public record JournalTimeline(List<JournalEntry> entries, @Nullable JournalCursor older) implements ReadModel {

    /**
     * The most entries one page may hold. Each kind is read one past the page, and that read is capped at 100, so a
     * page holds at most 99.
     */
    public static final int MAX_SIZE = 99;

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .noNullElements(entries, "entries")
                .observableCollection(entries, "entries")
                .valueObjectOrNull(older, "older")
                .isTrue(older == null || older.equals(lastPosition()), "olderIsLastPosition");
    }

    /**
     * The position of the page's last entry; null when there is no entry, or the last one or its sighting, stakeout or
     * story is missing (those are left to their own rules).
     */
    public @Nullable JournalCursor lastPosition() {
        if (entries == null || entries.isEmpty()) {
            return null;
        }
        JournalEntry last = entries.get(entries.size() - 1);
        boolean held = switch (last) {
            case null -> false;
            case JournalEntry.OfSighting of -> of.sighting() != null;
            case JournalEntry.OfStakeout of -> of.stakeout() != null && of.stakeout().info() != null;
            case JournalEntry.OfStory of -> of.story() != null;
        };
        return held ? last.position() : null;
    }
}
