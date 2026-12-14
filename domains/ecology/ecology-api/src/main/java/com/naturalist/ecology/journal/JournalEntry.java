package com.naturalist.ecology.journal;

import com.naturalist.ddd.EntityId;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;

import java.time.Instant;
import java.util.Comparator;
import java.util.function.Consumer;

/**
 * One entry of a naturalist's journal, of any kind, with the place it holds in the journal's one order: newest first and,
 * at one instant, by id ascending (the order {@link JournalCursor} names a position in).
 */
public sealed interface JournalEntry extends ReadModel permits JournalEntry.OfSighting, JournalEntry.OfStakeout, JournalEntry.OfStory {

    /** The journal's one order: newest first, and at one instant by id. */
    Comparator<JournalEntry> NEWEST_FIRST = Comparator.comparing(JournalEntry::at).reversed()
            .thenComparing(entry -> NamedValues.value(entry.id()).toString());

    /** When the entry happened: a sighting's observation, a stakeout's start, a story's writing. */
    Instant at();

    /** The entry's own id. */
    EntityId id();

    /** The position of this entry in the journal, the cursor of the page that ends with it. */
    default JournalCursor position() {
        return new JournalCursor(at(), NamedValues.value(id()));
    }

    /** A sighting in the journal. */
    record OfSighting(Sighting sighting) implements JournalEntry {

        @Override
        public Instant at() {
            return sighting.observedOn();
        }

        @Override
        public EntityId id() {
            return sighting.id();
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i.namedEntity(sighting, "sighting");
        }
    }

    /** A stakeout in the journal. */
    record OfStakeout(Stakeout stakeout) implements JournalEntry {

        @Override
        public Instant at() {
            return stakeout.startedOn();
        }

        @Override
        public EntityId id() {
            return stakeout.id();
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i.aggregate(stakeout, "stakeout");
        }
    }

    /** A story in the journal. */
    record OfStory(Story story) implements JournalEntry {

        @Override
        public Instant at() {
            return story.writtenOn();
        }

        @Override
        public EntityId id() {
            return story.id();
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i.namedEntity(story, "story");
        }
    }
}
