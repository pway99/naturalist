package com.naturalist.ecology.log;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Counts one naturalist's own log for a participant or an interaction (the {@link PatternQuery} port). A call makes
 * one read of the naturalist's sightings, one of their watches and one lookup of the conditions of both; the rest is
 * counting in memory.
 *
 * <p>A sighting matches when the participant took part ({@code Of}) or has exactly the interaction
 * ({@code Between}). For {@code Of}, a watch is in the pattern when the participant is its target or is among its
 * finds; the participant counts as seen on a watch that targeted it (even one that found nothing, which is data)
 * and on a watch that found it. Only watches whose target is the participant give rates: finds per ten minutes
 * are the visitors it drew. For {@code Between}, a watch is considered when its target is the interaction's
 * object, its finds match when they have the interaction's subject and kind, and it counts as seen only when it
 * found a match. A watch that found nothing still adds watched time and counts toward {@link Pattern#enough()}.
 *
 * <p>Dates are the garden's own: {@value LogSettings#GARDEN_ZONE_ID}. "Seen" ({@code firstSeen}, {@code lastSeen})
 * is every matching sighting and every watch the subject was seen on: for {@code Of}, a watch that targeted it (even
 * one that found nothing) or found it; for {@code Between}, a watch that found a match.
 *
 * <p>The pattern carries the sightings and watches behind its counts, newest first, from the same two reads.
 */
@DomainService
class EcologyPatternQueryImpl implements PatternQuery {

    private static final Observer observer = Observer.forClass(EcologyPatternQueryImpl.class);

    private static final BigDecimal TEN = BigDecimal.TEN;
    private static final BigDecimal COOL_BELOW = BigDecimal.TEN;
    private static final BigDecimal WARM_ABOVE = new BigDecimal("20");

    private final LogQuery log;
    private final ConditionQuery conditions;

    EcologyPatternQueryImpl(LogQuery log, ConditionQuery conditions) {
        this.log = Objects.requireNonNull(log, "log");
        this.conditions = Objects.requireNonNull(conditions, "conditions");
    }

    @Override
    public Pattern forNaturalist(NaturalistName naturalist, PatternSubject subject) {
        MethodObserver methodObserver = observer.forMethod("forNaturalist");
        methodObserver.arguments(i -> i
                .identifier(naturalist, "naturalist")
                .valueObject(subject, "subject"))
                .throwWhenInvalid();
        List<Sighting> sightings = log.sightings()
                .forNaturalistAndParticipants(naturalist, sightingSubjects(subject))
                .stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "sighting")))
                .filter(sighting -> matches(subject, sighting))
                .sorted(Comparator.comparing(Sighting::observedOn))
                .toList();
        List<Watch> watches = log.watches()
                .forNaturalistAndParticipants(naturalist, Set.of(watchTarget(subject)))
                .stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "watch")))
                .filter(watch -> inPattern(subject, watch))
                .sorted(Comparator.comparing(Watch::startedOn))
                .toList();
        LogConditions conditionsOf = conditions.forEntries(sightings, watches);
        List<Instant> seen = new ArrayList<>();
        sightings.forEach(sighting -> seen.add(sighting.observedOn()));
        watches.stream()
                .filter(watch -> seenOn(subject, watch))
                .forEach(watch -> seen.add(watch.startedOn()));
        return new Pattern(subject,
                seen.stream().min(Comparator.naturalOrder()).map(EcologyPatternQueryImpl::gardenDate).orElse(null),
                seen.stream().max(Comparator.naturalOrder()).map(EcologyPatternQueryImpl::gardenDate).orElse(null),
                bySoil(sightings, conditionsOf),
                bySoilTemperature(methodObserver, sightings, conditionsOf),
                ratesBySoil(subject, watches.stream().filter(watch -> targeted(subject, watch)).toList(),
                        conditionsOf),
                sightings.stream().map(Sighting::id).toList(),
                watches.stream().map(Watch::id).toList(),
                newestFirst(sightings, watches));
    }

    /** The sightings and watches behind the counts, in the log's order. */
    private static List<LogEntry> newestFirst(List<Sighting> sightings, List<Watch> watches) {
        List<LogEntry> entries = new ArrayList<>();
        sightings.forEach(sighting -> entries.add(new LogEntry.OfSighting(sighting)));
        watches.forEach(watch -> entries.add(new LogEntry.OfWatch(watch)));
        entries.sort(LogEntry.NEWEST_FIRST);
        return List.copyOf(entries);
    }

    private static Set<EntityRef> sightingSubjects(PatternSubject subject) {
        return switch (subject) {
            case PatternSubject.Of of -> Set.of(of.participant());
            case PatternSubject.Between between -> Set.of(between.subject(), between.object());
        };
    }

    private static EntityRef watchTarget(PatternSubject subject) {
        return switch (subject) {
            case PatternSubject.Of of -> of.participant();
            case PatternSubject.Between between -> between.object();
        };
    }

    private static boolean targeted(PatternSubject subject, Watch watch) {
        return watchTarget(subject).equals(watch.target().subject());
    }

    private static boolean foundAmong(PatternSubject subject, Watch watch) {
        return switch (subject) {
            case PatternSubject.Of of -> watch.found().stream().anyMatch(found -> found.subject().equals(of.participant()));
            case PatternSubject.Between between -> false;
        };
    }

    private static boolean inPattern(PatternSubject subject, Watch watch) {
        return targeted(subject, watch) || foundAmong(subject, watch);
    }

    /** Whether the watch is a place the subject was seen: it targeted it ({@code Of}), or it found a match. */
    private static boolean seenOn(PatternSubject subject, Watch watch) {
        return switch (subject) {
            case PatternSubject.Of of -> targeted(subject, watch) || watch.found().stream()
                    .anyMatch(found -> found.subject().equals(of.participant()) && found.count() > 0);
            case PatternSubject.Between between -> finds(subject, watch) > 0;
        };
    }

    private static boolean matches(PatternSubject subject, Sighting sighting) {
        return switch (subject) {
            case PatternSubject.Of of -> sighting.participants().stream()
                    .anyMatch(participant -> participant.subject().equals(of.participant()));
            case PatternSubject.Between between -> sighting.interactions()
                    .contains(new Interaction(between.subject(), between.kind(), between.object()));
        };
    }

    /** What the watch found that the subject is about: every find for {@code Of}, the matching ones for {@code Between}. */
    private static int finds(PatternSubject subject, Watch watch) {
        int total = 0;
        for (Watch.Found found : watch.found()) {
            boolean matching = switch (subject) {
                case PatternSubject.Of of -> true;
                case PatternSubject.Between between ->
                    found.subject().equals(between.subject()) && found.kind() == between.kind();
            };
            if (matching) {
                total += found.count();
            }
        }
        return total;
    }

    private static LocalDate gardenDate(Instant instant) {
        return instant.atZone(LogSettings.GARDEN).toLocalDate();
    }

    private static List<Pattern.Group> bySoil(List<Sighting> sightings, LogConditions conditionsOf) {
        Map<String, List<SightingId>> groups = new LinkedHashMap<>();
        for (Sighting sighting : sightings) {
            if (conditionsOf.of(sighting.id()).soilProfile() != null) {
                groups.computeIfAbsent(NamedValues.value(conditionsOf.of(sighting.id()).soilProfile()),
                        label -> new ArrayList<>()).add(sighting.id());
            }
        }
        return groupsOf(groups);
    }

    private static List<Pattern.Group> bySoilTemperature(MethodObserver methodObserver, List<Sighting> sightings,
                                                         LogConditions conditionsOf) {
        Map<String, List<SightingId>> groups = new LinkedHashMap<>();
        // an invalid reading is left out, counted once under the pattern's own scope
        Predicate<Conditions.SoilReading> validReading = methodObserver.validState(Level.WARN,
                (s, r) -> s.valueObject(r, "soilTemperature"));
        for (Sighting sighting : sightings) {
            Conditions.SoilReading reading = conditionsOf.of(sighting.id()).soilTemperature();
            if (reading != null && validReading.test(reading)) {
                groups.computeIfAbsent(temperatureLabel(reading), label -> new ArrayList<>()).add(sighting.id());
            }
        }
        return groupsOf(groups);
    }

    private static String temperatureLabel(Conditions.SoilReading reading) {
        String depth = NamedValues.value(reading.depth()).stripTrailingZeros().toPlainString();
        String band;
        if (reading.celsius().compareTo(COOL_BELOW) < 0) {
            band = "under 10 °C";
        } else if (reading.celsius().compareTo(WARM_ABOVE) > 0) {
            band = "over 20 °C";
        } else {
            band = "10–20 °C";
        }
        return "soil temperature at " + depth + " in: " + band;
    }

    private static List<Pattern.Group> groupsOf(Map<String, List<SightingId>> groups) {
        return groups.entrySet().stream()
                .map(group -> new Pattern.Group(group.getKey(), group.getValue().size(), List.copyOf(group.getValue())))
                .sorted(Comparator.comparing(Pattern.Group::count).reversed().thenComparing(Pattern.Group::label))
                .toList();
    }

    private static List<Pattern.RateGroup> ratesBySoil(PatternSubject subject, List<Watch> watches,
                                                       LogConditions conditionsOf) {
        Map<String, List<Watch>> groups = new LinkedHashMap<>();
        for (Watch watch : watches) {
            if (conditionsOf.of(watch.id()).soilProfile() != null) {
                groups.computeIfAbsent(NamedValues.value(conditionsOf.of(watch.id()).soilProfile()),
                        label -> new ArrayList<>()).add(watch);
            }
        }
        List<Pattern.RateGroup> rates = new ArrayList<>();
        for (Map.Entry<String, List<Watch>> group : groups.entrySet()) {
            long finds = 0;
            Duration watched = Duration.ZERO;
            for (Watch watch : group.getValue()) {
                finds += finds(subject, watch);
                watched = watched.plus(watch.duration());
            }
            BigDecimal perTenMinutes = BigDecimal.valueOf(finds).multiply(TEN).multiply(BigDecimal.valueOf(60))
                    .divide(BigDecimal.valueOf(watched.getSeconds()), 1, RoundingMode.HALF_UP);
            rates.add(new Pattern.RateGroup(group.getKey(), perTenMinutes, watched,
                    group.getValue().stream().map(Watch::id).toList()));
        }
        return rates.stream()
                .sorted(Comparator.comparing(Pattern.RateGroup::perTenMinutes).reversed()
                        .thenComparing(Pattern.RateGroup::label))
                .toList();
    }
}
