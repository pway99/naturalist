package com.naturalist.ecology.log;

import com.naturalist.ddd.EntityId;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;

import java.time.Instant;
import java.util.Comparator;
import java.util.function.Consumer;

/**
 * One entry of a naturalist's log, of any kind, with the place it holds in the log's one order: newest first and,
 * at one instant, by id ascending (the order {@link LogCursor} names a position in).
 */
public sealed interface LogEntry extends ReadModel permits LogEntry.OfSighting, LogEntry.OfWatch, LogEntry.OfStory {

    /** The log's one order: newest first, and at one instant by id. */
    Comparator<LogEntry> NEWEST_FIRST = Comparator.comparing(LogEntry::at).reversed()
            .thenComparing(entry -> NamedValues.value(entry.id()).toString());

    /** When the entry happened: a sighting's observation, a watch's start, a story's writing. */
    Instant at();

    /** The entry's own id. */
    EntityId id();

    /** The position of this entry in the log, the cursor of the page that ends with it. */
    default LogCursor position() {
        return new LogCursor(at(), NamedValues.value(id()));
    }

    /** A sighting in the log. */
    record OfSighting(Sighting sighting) implements LogEntry {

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

    /** A watch in the log. */
    record OfWatch(Watch watch) implements LogEntry {

        @Override
        public Instant at() {
            return watch.startedOn();
        }

        @Override
        public EntityId id() {
            return watch.id();
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i.namedEntity(watch, "watch");
        }
    }

    /** A story in the log. */
    record OfStory(Story story) implements LogEntry {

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
