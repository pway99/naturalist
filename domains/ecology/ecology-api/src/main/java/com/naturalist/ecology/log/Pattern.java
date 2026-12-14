package com.naturalist.ecology.log;

import com.naturalist.ddd.ReadModel;
import com.naturalist.ddd.ValueObject;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.WatchId;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Counts over one naturalist's own log for one participant or one interaction. Sightings say where it was seen,
 * never what it prefers: only {@link #watchRatesBySoil}, which count what came in the time watched, are a rate.
 * Honest about thin data: below {@link #MINIMUM_ENTRIES} entries {@link #enough()} is false and a caller shows
 * the counts without drawing a conclusion from them.
 *
 * @param subject                   what the pattern is about
 * @param firstSeen                 the garden-local date of the earliest sighting or watch find, or null when none
 * @param lastSeen                  the garden-local date of the latest, or null when none
 * @param sightingsBySoil           the sightings by the soil profile of their place
 * @param sightingsBySoilTemperature the sightings by the soil temperature near them, at the reading's depth
 * @param watchRatesBySoil          finds per ten minutes watched, by the soil profile of the watch's place
 * @param sightings                 every matching sighting, with or without conditions
 * @param watches                   every watch of the subject, including those that found nothing
 * @param entries                   the sightings and watches behind the counts, newest first
 *                                  ({@link LogEntry#NEWEST_FIRST}): the page lists them, and labels a group's
 *                                  entries from them by id without a second read
 */
public record Pattern(
        PatternSubject subject,
        @Nullable LocalDate firstSeen,
        @Nullable LocalDate lastSeen,
        List<Group> sightingsBySoil,
        List<Group> sightingsBySoilTemperature,
        List<RateGroup> watchRatesBySoil,
        List<SightingId> sightings,
        List<WatchId> watches,
        List<LogEntry> entries
) implements ReadModel {

    private static final Observer observer = Observer.forClass(Pattern.class);

    /** How many entries make a pattern worth reading. */
    public static final int MINIMUM_ENTRIES = 5;

    /** Whether there are enough entries (sightings and watches together) to read anything into the counts. */
    public boolean enough() {
        if (observer.state("enough", i -> i
                .notNull(sightings, "sightings")
                .notNull(watches, "watches"))
                .observe(Level.WARN).isNotValid()) {
            return false;
        }
        return sightings.size() + watches.size() >= MINIMUM_ENTRIES;
    }

    /** The sightings among {@link #entries}, by id; empty when the entries are missing (counted at WARN). */
    public Map<SightingId, Sighting> sightingEntries() {
        MethodObserver methodObserver = observer.forMethod("sightingEntries");
        if (methodObserver.state(i -> i
                .notNull(entries, "entries"))
                .observe(Level.WARN).isNotValid()) {
            return Map.of();
        }
        Predicate<LogEntry.OfSighting> sightingHeld = methodObserver.validState(Level.WARN,
                (c, of) -> c.notNull(of.sighting(), "sighting"));
        Map<SightingId, Sighting> byId = new LinkedHashMap<>();
        for (LogEntry entry : entries) {
            if (entry instanceof LogEntry.OfSighting of && sightingHeld.test(of)) {
                byId.put(of.sighting().id(), of.sighting());
            }
        }
        return byId;
    }

    /** The watches among {@link #entries}, by id; empty when the entries are missing (counted at WARN). */
    public Map<WatchId, Watch> watchEntries() {
        MethodObserver methodObserver = observer.forMethod("watchEntries");
        if (methodObserver.state(i -> i
                .notNull(entries, "entries"))
                .observe(Level.WARN).isNotValid()) {
            return Map.of();
        }
        Predicate<LogEntry.OfWatch> watchHeld = methodObserver.validState(Level.WARN,
                (c, of) -> c.notNull(of.watch(), "watch"));
        Map<WatchId, Watch> byId = new LinkedHashMap<>();
        for (LogEntry entry : entries) {
            if (entry instanceof LogEntry.OfWatch of && watchHeld.test(of)) {
                byId.put(of.watch().id(), of.watch());
            }
        }
        return byId;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(subject, "subject")
                .notNull(sightingsBySoil, "sightingsBySoil")
                .noNullElements(sightingsBySoil, "sightingsBySoil")
                .valueObjectCollection(sightingsBySoil, "sightingsBySoil")
                .notNull(sightingsBySoilTemperature, "sightingsBySoilTemperature")
                .noNullElements(sightingsBySoilTemperature, "sightingsBySoilTemperature")
                .valueObjectCollection(sightingsBySoilTemperature, "sightingsBySoilTemperature")
                .notNull(watchRatesBySoil, "watchRatesBySoil")
                .noNullElements(watchRatesBySoil, "watchRatesBySoil")
                .valueObjectCollection(watchRatesBySoil, "watchRatesBySoil")
                .notNull(sightings, "sightings")
                .noNullElements(sightings, "sightings")
                .notNull(watches, "watches")
                .noNullElements(watches, "watches")
                .noNullElements(entries, "entries")
                .observableCollection(entries, "entries")
                .whenNotNull(sightings, s -> s
                        .whenNotNull(watches, w -> w
                                .whenNotNull(entries, e -> e
                                        .isTrue(entriesMatchCounts(), "entriesMatchCounts"))));
    }

    /**
     * Whether the entries are the sightings and watches behind the counts, and nothing else: the sighting entries'
     * ids are the {@link #sightings}, the watch entries' ids are the {@link #watches}, and there is no story.
     * An entry whose sighting or watch is missing has no id, so it is a mismatch; a null entry is left to its own rule.
     */
    private boolean entriesMatchCounts() {
        List<SightingId> sightingIds = entries.stream()
                .filter(LogEntry.OfSighting.class::isInstance)
                .map(LogEntry.OfSighting.class::cast)
                .filter(of -> of.sighting() != null)
                .map(of -> of.sighting().id())
                .collect(Collectors.toList());
        List<WatchId> watchIds = entries.stream()
                .filter(LogEntry.OfWatch.class::isInstance)
                .map(LogEntry.OfWatch.class::cast)
                .filter(of -> of.watch() != null)
                .map(of -> of.watch().id())
                .collect(Collectors.toList());
        boolean noStory = entries.stream().noneMatch(LogEntry.OfStory.class::isInstance);
        return noStory
                && sightingIds.size() == sightings.size() && sightings.containsAll(sightingIds)
                && watchIds.size() == watches.size() && watches.containsAll(watchIds);
    }

    /**
     * Sightings that share one condition.
     *
     * @param label   what the condition is, for display
     * @param count   how many sightings, at least one
     * @param entries those sightings
     */
    public record Group(String label, Integer count, List<SightingId> entries) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notBlank(label, "label")
                    .atLeast(count, 1, "countPositive")
                    .notNull(entries, "entries")
                    .noNullElements(entries, "entries");
        }
    }

    /**
     * Watches that share one soil profile.
     *
     * @param label         the soil profile name
     * @param perTenMinutes matching finds per ten minutes watched, at one decimal place
     * @param watched       the total time those watches ran
     * @param entries       those watches, empty ones included
     */
    public record RateGroup(String label, BigDecimal perTenMinutes, Duration watched, List<WatchId> entries)
            implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notBlank(label, "label")
                    .notNull(perTenMinutes, "perTenMinutes")
                    .notNull(watched, "watched")
                    .notNull(entries, "entries")
                    .noNullElements(entries, "entries");
        }
    }
}
