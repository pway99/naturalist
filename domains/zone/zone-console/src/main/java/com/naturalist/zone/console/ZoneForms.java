package com.naturalist.zone.console;

import com.naturalist.zone.ZoneName;
import com.naturalist.zone.ZoneSharing;
import com.naturalist.zone.ZoneType;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Reads the zone forms. Each reader returns the typed value or the plain-words refusal to show; the controller counts
 * a refused form where it answers it.
 */
final class ZoneForms {

    static final String NAME_REFUSAL = "Give the zone a name of up to 64 characters.";
    static final String TYPE_REFUSAL = "Choose what kind of zone it is.";
    static final String SHARING_REFUSAL = "Choose who can see the zone.";
    static final String NAME_TAKEN_REFUSAL = "You already have a zone with that name.";
    static final String GENERIC_REFUSAL = "That could not be saved. Check the fields and try again.";

    /** The only {@code then} values: where to go after adding a zone. Anything else is ignored. */
    static final String THEN_SIGHTING = "sighting";
    static final String THEN_STAKEOUT = "stakeout";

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
        return name.isValid() ? new Parsed<>(name, List.of()) : new Parsed<>(null, List.of(NAME_REFUSAL));
    }

    static Parsed<ZoneType> type(@Nullable String text) {
        Optional<ZoneType> found = Arrays.stream(ZoneType.values())
                .filter(each -> each.name().equals(text))
                .findFirst();
        return found.map(type -> new Parsed<>(type, List.<String>of()))
                .orElseGet(() -> new Parsed<>(null, List.of(TYPE_REFUSAL)));
    }

    static Parsed<ZoneSharing> sharing(@Nullable String text) {
        Optional<ZoneSharing> found = Arrays.stream(ZoneSharing.values())
                .filter(each -> each.name().equals(text))
                .findFirst();
        return found.map(sharing -> new Parsed<>(sharing, List.<String>of()))
                .orElseGet(() -> new Parsed<>(null, List.of(SHARING_REFUSAL)));
    }

    /** Whether {@code then} is one of the values that means something. */
    static boolean knownThen(@Nullable String then) {
        return THEN_SIGHTING.equals(then) || THEN_STAKEOUT.equals(then);
    }

    /** {@code then} when it is a known value, else empty: the form never carries anything else along. */
    static String thenOrEmpty(@Nullable String then) {
        return knownThen(then) ? then : "";
    }
}
