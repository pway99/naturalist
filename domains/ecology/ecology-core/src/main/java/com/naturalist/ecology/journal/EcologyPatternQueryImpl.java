package com.naturalist.ecology.journal;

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
import java.util.Set;
import java.util.function.Predicate;

/**
 * Counts one naturalist's own journal for a participant or an interaction (the {@link PatternQuery} port). A call makes
 * one read of the naturalist's sightings, one of their stakeouts and one lookup of the conditions of both; the rest is
 * counting in memory.
 *
 * <p>A sighting matches when the participant took part ({@code Of}) or has exactly the interaction
 * ({@code Between}). For {@code Of}, a stakeout is in the pattern when the participant is its target or is among its
 * finds; the participant counts as seen on a stakeout that targeted it (even one that found nothing, which is data)
 * and on a stakeout that found it. Only stakeouts whose target is the participant give rates: finds per ten minutes
 * are the visitors it drew. For {@code Between}, a stakeout is considered when its target is the interaction's
 * object, its finds match when they have the interaction's subject and kind, and it counts as seen only when it
 * found a match. A stakeout that found nothing still adds watched time and counts toward {@link Pattern#enough()}.
 *
 * <p>A zone's stakeout has no target, so it never gives a rate. An organism spotted in one counts as seen on it, as
 * {@code Of}, whether or not a number was given: a find without a count stands for one. It records no interaction, so
 * it is never in a {@code Between} pattern.
 *
 * <p>Dates are the garden's own: {@value JournalSettings#GARDEN_ZONE_ID}. "Seen" ({@code firstSeen}, {@code lastSeen})
 * is every matching sighting and every stakeout the subject was seen on: for {@code Of}, a stakeout that targeted it (even
 * one that found nothing) or found it; for {@code Between}, a stakeout that found a match.
 *
 * <p>The pattern carries the sightings and stakeouts behind its counts, newest first, from the same two reads.
 */
@DomainService
class EcologyPatternQueryImpl implements PatternQuery {

    private static final Observer observer = Observer.forClass(EcologyPatternQueryImpl.class);

    private static final BigDecimal TEN = BigDecimal.TEN;
    private static final BigDecimal COOL_BELOW = BigDecimal.TEN;
    private static final BigDecimal WARM_ABOVE = new BigDecimal("20");

    private final JournalQuery journal;
    private final ConditionQuery conditions;

    EcologyPatternQueryImpl(JournalQuery journal, ConditionQuery conditions) {
        this.journal = journal;
        this.conditions = conditions;
    }

    @Override
    public Pattern forNaturalist(NaturalistName naturalist, PatternSubject subject) {
        MethodObserver methodObserver = observer.forMethod("forNaturalist");
        methodObserver.arguments(i -> i
                .identifier(naturalist, "naturalist")
                .valueObject(subject, "subject"))
                .throwWhenInvalid();
        List<Sighting> sightings = journal.sightings()
                .forNaturalistAndParticipants(naturalist, sightingSubjects(subject))
                .stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "sighting")))
                .filter(sighting -> matches(subject, sighting))
                .sorted(Comparator.comparing(Sighting::observedOn))
                .toList();
        List<Stakeout> stakeouts = journal.stakeouts()
                .forNaturalistAndParticipants(naturalist, Set.of(stakeoutTarget(subject)))
                .stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.aggregate(e, "stakeout")))
                .filter(stakeout -> inPattern(subject, stakeout))
                .sorted(Comparator.comparing(Stakeout::startedOn))
                .toList();
        JournalConditions conditionsOf = conditions.forEntries(sightings, stakeouts);
        List<Instant> seen = new ArrayList<>();
        sightings.forEach(sighting -> seen.add(sighting.observedOn()));
        stakeouts.stream()
                .filter(stakeout -> seenOn(subject, stakeout))
                .forEach(stakeout -> seen.add(stakeout.startedOn()));
        return new Pattern(subject,
                seen.stream().min(Comparator.naturalOrder()).map(EcologyPatternQueryImpl::gardenDate).orElse(null),
                seen.stream().max(Comparator.naturalOrder()).map(EcologyPatternQueryImpl::gardenDate).orElse(null),
                bySoil(sightings, conditionsOf),
                bySoilTemperature(methodObserver, sightings, conditionsOf),
                ratesBySoil(subject, stakeouts.stream().filter(stakeout -> targeted(subject, stakeout)).toList(),
                        conditionsOf),
                sightings.stream().map(Sighting::id).toList(),
                stakeouts.stream().map(Stakeout::id).toList(),
                newestFirst(sightings, stakeouts));
    }

    /** The sightings and stakeouts behind the counts, in the journal's order. */
    private static List<JournalEntry> newestFirst(List<Sighting> sightings, List<Stakeout> stakeouts) {
        List<JournalEntry> entries = new ArrayList<>();
        sightings.forEach(sighting -> entries.add(new JournalEntry.OfSighting(sighting)));
        stakeouts.forEach(stakeout -> entries.add(new JournalEntry.OfStakeout(stakeout)));
        entries.sort(JournalEntry.NEWEST_FIRST);
        return List.copyOf(entries);
    }

    private static Set<EntityRef> sightingSubjects(PatternSubject subject) {
        return switch (subject) {
            case PatternSubject.Of of -> Set.of(of.participant());
            case PatternSubject.Between between -> Set.of(between.subject(), between.object());
        };
    }

    private static EntityRef stakeoutTarget(PatternSubject subject) {
        return switch (subject) {
            case PatternSubject.Of of -> of.participant();
            case PatternSubject.Between between -> between.object();
        };
    }

    private static boolean targeted(PatternSubject subject, Stakeout stakeout) {
        return stakeoutTarget(subject).equals(stakeout.target().organism());
    }

    private static boolean foundAmong(PatternSubject subject, Stakeout stakeout) {
        return switch (subject) {
            case PatternSubject.Of of -> stakeout.finds().stream()
                    .anyMatch(found -> of.participant().equals(found.subject()));
            case PatternSubject.Between between -> false;
        };
    }

    private static boolean inPattern(PatternSubject subject, Stakeout stakeout) {
        return targeted(subject, stakeout) || foundAmong(subject, stakeout);
    }

    /** Whether the stakeout is a place the subject was seen: it targeted it ({@code Of}), or it found a match. */
    private static boolean seenOn(PatternSubject subject, Stakeout stakeout) {
        return switch (subject) {
            case PatternSubject.Of of -> targeted(subject, stakeout) || stakeout.finds().stream()
                    .anyMatch(find -> of.participant().equals(find.subject()) && counted(find.found()) > 0);
            case PatternSubject.Between between -> finds(subject, stakeout) > 0;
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

    /** What the stakeout found that the subject is about: every find for {@code Of}, the matching ones for {@code Between}. */
    private static int finds(PatternSubject subject, Stakeout stakeout) {
        int total = 0;
        for (StakeoutFind find : stakeout.finds()) {
            boolean matching = switch (subject) {
                case PatternSubject.Of of -> true;
                case PatternSubject.Between between -> find.found() instanceof Found.Visitor visitor
                        && between.subject().equals(visitor.subject()) && visitor.kind() == between.kind();
            };
            if (matching) {
                total += counted(find.found());
            }
        }
        return total;
    }

    /** How many a find stands for: one when the naturalist named no number. */
    private static int counted(Found found) {
        Integer count = found.count();
        return count == null ? 1 : count;
    }

    private static LocalDate gardenDate(Instant instant) {
        return instant.atZone(JournalSettings.GARDEN).toLocalDate();
    }

    private static List<Pattern.Group> bySoil(List<Sighting> sightings, JournalConditions conditionsOf) {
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
                                                         JournalConditions conditionsOf) {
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
        BigDecimal celsius = NamedValues.value(reading.celsius());
        String band;
        if (celsius.compareTo(COOL_BELOW) < 0) {
            band = "under 10 °C";
        } else if (celsius.compareTo(WARM_ABOVE) > 0) {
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

    private static List<Pattern.RateGroup> ratesBySoil(PatternSubject subject, List<Stakeout> stakeouts,
                                                       JournalConditions conditionsOf) {
        Map<String, List<Stakeout>> groups = new LinkedHashMap<>();
        for (Stakeout stakeout : stakeouts) {
            if (conditionsOf.of(stakeout.id()).soilProfile() != null) {
                groups.computeIfAbsent(NamedValues.value(conditionsOf.of(stakeout.id()).soilProfile()),
                        label -> new ArrayList<>()).add(stakeout);
            }
        }
        List<Pattern.RateGroup> rates = new ArrayList<>();
        for (Map.Entry<String, List<Stakeout>> group : groups.entrySet()) {
            long finds = 0;
            Duration watched = Duration.ZERO;
            for (Stakeout stakeout : group.getValue()) {
                finds += finds(subject, stakeout);
                watched = watched.plus(stakeout.duration());
            }
            BigDecimal perTenMinutes = BigDecimal.valueOf(finds).multiply(TEN).multiply(BigDecimal.valueOf(60))
                    .divide(BigDecimal.valueOf(watched.getSeconds()), 1, RoundingMode.HALF_UP);
            rates.add(new Pattern.RateGroup(group.getKey(), perTenMinutes, watched,
                    group.getValue().stream().map(Stakeout::id).toList()));
        }
        return rates.stream()
                .sorted(Comparator.comparing(Pattern.RateGroup::perTenMinutes).reversed()
                        .thenComparing(Pattern.RateGroup::label))
                .toList();
    }
}
