package com.naturalist.ecology.journal;

import com.naturalist.ddd.ReadModel;
import com.naturalist.ddd.ValueObject;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.StakeoutId;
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
 * Counts over one naturalist's own journal for one participant or one interaction. Sightings say where it was seen,
 * never what it prefers: only {@link #stakeoutRatesBySoil}, which count what came in the time watched, are a rate.
 * Honest about thin data: below {@link #MINIMUM_ENTRIES} entries {@link #enough()} is false and a caller shows
 * the counts without drawing a conclusion from them.
 *
 * @param subject                   what the pattern is about
 * @param firstSeen                 the garden-local date of the earliest sighting or stakeout find, or null when none
 * @param lastSeen                  the garden-local date of the latest, or null when none
 * @param sightingsBySoil           the sightings by the soil profile of their place
 * @param sightingsBySoilTemperature the sightings by the soil temperature near them, at the reading's depth
 * @param stakeoutRatesBySoil       finds per ten minutes watched, by the soil profile of the stakeout's place
 * @param sightings                 every matching sighting, with or without conditions
 * @param stakeouts                 every stakeout of the subject, including those that found nothing
 * @param entries                   the sightings and stakeouts behind the counts, newest first
 *                                  ({@link JournalEntry#NEWEST_FIRST}): the page lists them, and labels a group's
 *                                  entries from them by id without a second read
 */
public record Pattern(
        PatternSubject subject,
        @Nullable LocalDate firstSeen,
        @Nullable LocalDate lastSeen,
        List<Group> sightingsBySoil,
        List<Group> sightingsBySoilTemperature,
        List<RateGroup> stakeoutRatesBySoil,
        List<SightingId> sightings,
        List<StakeoutId> stakeouts,
        List<JournalEntry> entries
) implements ReadModel {

    private static final Observer observer = Observer.forClass(Pattern.class);

    /** How many entries make a pattern worth reading. */
    public static final int MINIMUM_ENTRIES = 5;

    /** Whether there are enough entries (sightings and stakeouts together) to read anything into the counts. */
    public boolean enough() {
        if (observer.state("enough", i -> i
                .notNull(sightings, "sightings")
                .notNull(stakeouts, "stakeouts"))
                .observe(Level.WARN).isNotValid()) {
            return false;
        }
        return sightings.size() + stakeouts.size() >= MINIMUM_ENTRIES;
    }

    /** The sightings among {@link #entries}, by id; empty when the entries are missing (counted at WARN). */
    public Map<SightingId, Sighting> sightingEntries() {
        MethodObserver methodObserver = observer.forMethod("sightingEntries");
        if (methodObserver.state(i -> i
                .notNull(entries, "entries"))
                .observe(Level.WARN).isNotValid()) {
            return Map.of();
        }
        Predicate<JournalEntry.OfSighting> sightingHeld = methodObserver.validState(Level.WARN,
                (c, of) -> c.notNull(of.sighting(), "sighting"));
        Map<SightingId, Sighting> byId = new LinkedHashMap<>();
        for (JournalEntry entry : entries) {
            if (entry instanceof JournalEntry.OfSighting of && sightingHeld.test(of)) {
                byId.put(of.sighting().id(), of.sighting());
            }
        }
        return byId;
    }

    /** The stakeouts among {@link #entries}, by id; empty when the entries are missing (counted at WARN). */
    public Map<StakeoutId, Stakeout> stakeoutEntries() {
        MethodObserver methodObserver = observer.forMethod("stakeoutEntries");
        if (methodObserver.state(i -> i
                .notNull(entries, "entries"))
                .observe(Level.WARN).isNotValid()) {
            return Map.of();
        }
        Predicate<JournalEntry.OfStakeout> stakeoutHeld = methodObserver.validState(Level.WARN,
                (c, of) -> c
                        .notNull(of.stakeout(), "stakeout")
                        .whenNotNull(of.stakeout(), held -> held.notNull(of.stakeout().info(), "stakeoutInfo")));
        Map<StakeoutId, Stakeout> byId = new LinkedHashMap<>();
        for (JournalEntry entry : entries) {
            if (entry instanceof JournalEntry.OfStakeout of && stakeoutHeld.test(of)) {
                byId.put(of.stakeout().id(), of.stakeout());
            }
        }
        return byId;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(subject, "subject")
                .isTrue((firstSeen == null) == (lastSeen == null), "firstAndLastSeenTogether")
                .atLeastOrNull(lastSeen, firstSeen, "lastSeenNotBeforeFirstSeen")
                .notNull(sightingsBySoil, "sightingsBySoil")
                .noNullElements(sightingsBySoil, "sightingsBySoil")
                .valueObjectCollection(sightingsBySoil, "sightingsBySoil")
                .notNull(sightingsBySoilTemperature, "sightingsBySoilTemperature")
                .noNullElements(sightingsBySoilTemperature, "sightingsBySoilTemperature")
                .valueObjectCollection(sightingsBySoilTemperature, "sightingsBySoilTemperature")
                .notNull(stakeoutRatesBySoil, "stakeoutRatesBySoil")
                .noNullElements(stakeoutRatesBySoil, "stakeoutRatesBySoil")
                .valueObjectCollection(stakeoutRatesBySoil, "stakeoutRatesBySoil")
                .notNull(sightings, "sightings")
                .noNullElements(sightings, "sightings")
                .notNull(stakeouts, "stakeouts")
                .noNullElements(stakeouts, "stakeouts")
                .noNullElements(entries, "entries")
                .observableCollection(entries, "entries")
                .whenNotNull(sightings, s -> s
                        .whenNotNull(stakeouts, w -> w
                                .whenNotNull(entries, e -> e
                                        .isTrue(entriesMatchCounts(), "entriesMatchCounts"))));
    }

    /**
     * Whether the entries are the sightings and stakeouts behind the counts, and nothing else: the sighting entries'
     * ids are the {@link #sightings}, the stakeout entries' ids are the {@link #stakeouts}, and there is no story.
     * An entry whose sighting or stakeout is missing has no id, so it is a mismatch; a null entry is left to its own rule.
     */
    private boolean entriesMatchCounts() {
        List<SightingId> sightingIds = entries.stream()
                .filter(JournalEntry.OfSighting.class::isInstance)
                .map(JournalEntry.OfSighting.class::cast)
                .filter(of -> of.sighting() != null)
                .map(of -> of.sighting().id())
                .collect(Collectors.toList());
        List<StakeoutId> stakeoutIds = entries.stream()
                .filter(JournalEntry.OfStakeout.class::isInstance)
                .map(JournalEntry.OfStakeout.class::cast)
                .filter(of -> of.stakeout() != null && of.stakeout().info() != null)
                .map(of -> of.stakeout().id())
                .collect(Collectors.toList());
        boolean noStory = entries.stream().noneMatch(JournalEntry.OfStory.class::isInstance);
        return noStory
                && sightingIds.size() == sightings.size() && sightings.containsAll(sightingIds)
                && stakeoutIds.size() == stakeouts.size() && stakeouts.containsAll(stakeoutIds);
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
     * Stakeouts that share one soil profile.
     *
     * @param label         the soil profile name
     * @param perTenMinutes matching finds per ten minutes watched, at one decimal place
     * @param watched       the total time those stakeouts ran
     * @param entries       those stakeouts, empty ones included
     */
    public record RateGroup(String label, BigDecimal perTenMinutes, Duration watched, List<StakeoutId> entries)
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
