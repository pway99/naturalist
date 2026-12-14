package com.naturalist.ecology.log;

import com.naturalist.ddd.ReadModel;
import com.naturalist.ddd.ValueObject;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.WatchId;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;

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
 */
public record Pattern(
        PatternSubject subject,
        @Nullable LocalDate firstSeen,
        @Nullable LocalDate lastSeen,
        List<Group> sightingsBySoil,
        List<Group> sightingsBySoilTemperature,
        List<RateGroup> watchRatesBySoil,
        List<SightingId> sightings,
        List<WatchId> watches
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
                .noNullElements(watches, "watches");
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
