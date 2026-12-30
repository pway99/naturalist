package com.naturalist.zone.console;

import com.naturalist.ddd.Enums;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.ZoneSharing;
import com.naturalist.zone.ZoneType;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * Reads the zone forms. Each reader returns the typed value or the plain-words refusal to show, and counts what it
 * refuses at INFO; the controller counts the refused form where it answers it.
 */
final class ZoneForms {

    static final String NAME_REFUSAL = "Give the zone a name of up to 64 characters.";
    static final String TYPE_REFUSAL = "Choose what kind of zone it is.";
    static final String SHARING_REFUSAL = "Choose who can see the zone.";
    static final String NAME_TAKEN_REFUSAL = "You already have a zone with that name.";
    static final String TAKEN_ON_REFUSAL = "Give the day the photos were taken, today or earlier.";
    static final String GENERIC_REFUSAL = "That could not be saved. Check the fields and try again.";

    /** The only {@code then} values: where to go after adding a zone. Anything else is ignored. */
    static final String THEN_SIGHTING = "sighting";
    static final String THEN_STAKEOUT = "stakeout";
    static final String THEN_ZONE_STAKEOUT = "zone-stakeout";

    private static final Observer observer = Observer.forClass(ZoneForms.class);

    private ZoneForms() {
    }

    /** A value read from a form, or the refusals for it. */
    record Parsed<T>(@Nullable T value, List<String> errors) {
        boolean refused() {
            return !errors.isEmpty();
        }
    }

    static Parsed<ZoneName> name(@Nullable String text) {
        ZoneName name = ZoneName.of(text);
        return observer.arguments("name", i -> i
                .namedValue(name, "text"))
                .observe(Level.INFO)
                .whenValid(() -> new Parsed<>(name, List.of()))
                .otherwise(() -> new Parsed<>(null, List.of(NAME_REFUSAL)));
    }

    static Parsed<ZoneType> type(@Nullable String text) {
        return observer.arguments("type", i -> i
                .notBlank(text, "text")
                .enumValue(text, ZoneType.class, "text"))
                .observe(Level.INFO)
                .whenValid(() -> new Parsed<>(Enums.named(ZoneType.class, text), List.of()))
                .otherwise(() -> new Parsed<>(null, List.of(TYPE_REFUSAL)));
    }

    static Parsed<ZoneSharing> sharing(@Nullable String text) {
        return observer.arguments("sharing", i -> i
                .notBlank(text, "text")
                .enumValue(text, ZoneSharing.class, "text"))
                .observe(Level.INFO)
                .whenValid(() -> new Parsed<>(Enums.named(ZoneSharing.class, text), List.of()))
                .otherwise(() -> new Parsed<>(null, List.of(SHARING_REFUSAL)));
    }

    /**
     * The day the photos show the zone: blank means {@code today}; a date after {@code today}, or text that is not a
     * date, is refused (counted at INFO: the browser's date field should not have sent it).
     */
    static Parsed<LocalDate> takenOn(@Nullable String text, LocalDate today) {
        MethodObserver methodObserver = observer.forMethod("takenOn");
        methodObserver.arguments(i -> i
                .notNull(today, "today"))
                .throwWhenInvalid();
        if (text == null || text.isBlank()) {
            return new Parsed<>(today, List.of());
        }
        LocalDate read;
        try {
            read = LocalDate.parse(text.strip());
        } catch (DateTimeParseException unreadable) {
            methodObserver.refused("takenOnReadable").observe(Level.INFO);
            return new Parsed<>(null, List.of(TAKEN_ON_REFUSAL));
        }
        if (methodObserver.arguments(i -> i
                .isTrue(!read.isAfter(today), "takenOnNotAfterToday"))
                .observe(Level.INFO)
                .isNotValid()) {
            return new Parsed<>(null, List.of(TAKEN_ON_REFUSAL));
        }
        return new Parsed<>(read, List.of());
    }

    /** Whether {@code then} is one of the values that means something. */
    static boolean knownThen(@Nullable String then) {
        return THEN_SIGHTING.equals(then) || THEN_STAKEOUT.equals(then) || THEN_ZONE_STAKEOUT.equals(then);
    }
}
