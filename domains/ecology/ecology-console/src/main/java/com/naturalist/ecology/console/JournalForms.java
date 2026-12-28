package com.naturalist.ecology.console;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.Request;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.ecology.journal.Interaction;
import com.naturalist.ecology.journal.IdentifyRow;
import com.naturalist.ecology.journal.InteractionKind;
import com.naturalist.ecology.journal.JournalCursor;
import com.naturalist.ecology.journal.JournalSettings;
import com.naturalist.ecology.journal.Participant;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.ecology.journal.StakeoutFind;
import com.naturalist.ecology.journal.StakeoutInfo;
import com.naturalist.ecology.journal.Story;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;
import org.jspecify.annotations.Nullable;
import org.springframework.util.MultiValueMap;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Reads the journal's forms. A form posts plain strings; this turns them into the values a command takes, or into
 * the sentences that tell the naturalist what to fix. It never throws on what a visitor typed, and it says what
 * is wrong in words: no constraint name leaves it.
 *
 * <p>An organism travels through a form as one string, {@code domain|rank|name}, which the controller's codec
 * turns back into the typed reference.
 */
final class JournalForms {

    static final String SEPARATOR = "|";

    private static final Observer observer = Observer.forClass(JournalForms.class);

    private static final Pattern SLUG = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*");

    /** The refusal of a zone, or sub-zone, the garden does not have: the form's own and the command's alike. */
    static final String UNKNOWN_ZONE_REFUSAL = "That zone, or sub-zone, is not one the garden has.";

    /** The refusal of a second identify row: one identification per save. */
    static final String ONE_IDENTIFY_REFUSAL =
            "Identify one organism per save. Add the others by editing the sighting.";

    private JournalForms() {
    }

    /** A parsed form: the value when every field was readable, else the sentences to show. */
    record Parsed<T>(@Nullable T value, List<String> errors) {

        boolean ok() {
            return errors.isEmpty();
        }
    }

    /**
     * A parsed sighting form. {@code participants} are the rows that searched the catalogue; {@code identify} is the
     * one row that identifies from a photo, or null when no row does.
     */
    record SightingInput(Instant observedOn, List<Participant> participants, List<Interaction> interactions,
                         @Nullable ZoneId zone, @Nullable SubZoneName subZone, @Nullable String notes,
                         @Nullable IdentifyInput identify) implements Request {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notNull(observedOn, "observedOn")
                    .valueObjectCollection(participants, "participants")
                    .valueObjectCollection(interactions, "interactions")
                    .entityIdOrNull(zone, "zone")
                    .entityNameOrNull(subZone, "subZone")
                    .whenNotNull(notes, c -> c.maxLength(notes, Sighting.MAX_NOTES_LENGTH, "notes"))
                    .whenNotNull(identify, c -> c.notBlank(identify.target(), "identify.target"));
        }
    }

    /** The identify row as posted, without its photo: what to identify, and the participant's count and stage. */
    record IdentifyInput(String target, @Nullable Integer count, @Nullable String stage) {
    }

    record StakeoutInput(Instant startedOn, Duration duration, Participant target, List<FindInput> finds,
                         @Nullable ZoneId zone, @Nullable SubZoneName subZone, @Nullable String notes) {

        /** The finds as entities of the stakeout, each with a new id. */
        List<StakeoutFind> findsOf(StakeoutId stakeout) {
            return finds.stream().map(find -> find.of(stakeout)).toList();
        }
    }

    /** One row of the finds a stakeout form names: what came, how it met the target, and how many. */
    record FindInput(EntityRef subject, InteractionKind kind, Integer count) {

        StakeoutFind of(StakeoutId stakeout) {
            return StakeoutFind.of(stakeout, subject, kind, count);
        }
    }

    record StoryInput(String title, String body, List<SightingId> sightings, List<StakeoutId> stakeouts)
            implements Request {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notBlank(title, "title")
                    .notBlank(body, "body")
                    .entityIdCollection(sightings, "sightings")
                    .entityIdCollection(stakeouts, "stakeouts");
        }
    }

    static Parsed<SightingInput> sighting(MultiValueMap<String, String> form, Function<String, EntityRef> refs) {
        observer.arguments("sighting", i -> i
                .notNull(form, "form")
                .notNull(refs, "refs")).throwWhenInvalid();
        List<String> errors = new ArrayList<>();
        Instant observedOn = when(form, "observedOn", "Say when you saw it.", errors);

        List<Participant> participants = new ArrayList<>();
        Set<EntityRef> seen = new HashSet<>();
        List<String> encoded = all(form, "participantRef");
        List<String> counts = all(form, "participantCount");
        List<String> stages = all(form, "participantStage");
        List<String> modes = all(form, "participantMode");
        IdentifyInput identify = null;
        int identifyRows = 0;
        for (int row = 0; row < Math.max(encoded.size(), modes.size()); row++) {
            if (identifying(modes, row)) {
                identifyRows++;
                identify = new IdentifyInput(first(form, "identifyTarget").strip(), count(counts, row, errors),
                        stage(stages, row, errors));
                continue;
            }
            if (at(encoded, row).isBlank()) {
                continue;
            }
            EntityRef ref = refs.apply(encoded.get(row));
            if (ref == null) {
                errors.add(labelOf(encoded.get(row)) + " is not in the catalogue. Pick an organism from the list.");
                continue;
            }
            if (!seen.add(ref)) {
                errors.add(labelOf(encoded.get(row)) + " is in the sighting twice.");
                continue;
            }
            participants.add(new Participant(ref, count(counts, row, errors),
                    stage(stages, row, errors)));
        }
        if (identifyRows > 1) {
            errors.add(ONE_IDENTIFY_REFUSAL);
            identify = null;
        } else if (identify != null) {
            target(identify.target(), errors);
        }
        if (participants.isEmpty() && identifyRows == 0
                && errors.stream().noneMatch(error -> error.contains("catalogue"))) {
            errors.add("Add at least one organism.");
        }

        List<Interaction> interactions = new ArrayList<>();
        List<String> subjects = all(form, "interactionSubject");
        List<String> kinds = all(form, "interactionKind");
        List<String> objects = all(form, "interactionObject");
        for (int row = 0; row < subjects.size(); row++) {
            String kind = at(kinds, row);
            String object = at(objects, row);
            if (subjects.get(row).isBlank() && kind.isBlank() && object.isBlank()) {
                continue;
            }
            EntityRef subject = subjects.get(row).isBlank() ? null : refs.apply(subjects.get(row));
            EntityRef target = object.isBlank() ? null : refs.apply(object);
            InteractionKind parsedKind = kind(kind);
            if (subject == null || target == null || parsedKind == null) {
                errors.add("Finish each interaction: who, what they did, and to whom.");
            } else if (subject.equals(target)) {
                errors.add("An organism cannot do something to itself.");
            } else if (!seen.contains(subject) || !seen.contains(target)) {
                errors.add("An interaction can only be between organisms in this sighting.");
            } else {
                interactions.add(new Interaction(subject, parsedKind, target));
            }
        }

        ZoneId zone = zone(form, errors);
        SubZoneName subZone = subZone(form, zone, errors);
        String notes = notes(form, Sighting.MAX_NOTES_LENGTH, errors);
        if (!errors.isEmpty()) {
            return new Parsed<>(null, List.copyOf(errors));
        }
        return new Parsed<>(new SightingInput(observedOn, List.copyOf(participants), List.copyOf(interactions),
                zone, subZone, notes, identify), List.of());
    }

    static Parsed<StakeoutInput> stakeout(MultiValueMap<String, String> form, Function<String, EntityRef> refs) {
        MethodObserver methodObserver = observer.forMethod("stakeout");
        methodObserver.arguments(i -> i
                .notNull(form, "form")
                .notNull(refs, "refs")).throwWhenInvalid();
        List<String> errors = new ArrayList<>();
        Instant startedOn = when(form, "startedOn", "Say when the stakeout began.", errors);

        Duration duration = null;
        String minutes = first(form, "minutes");
        try {
            long parsed = Long.parseLong(minutes.trim());
            if (parsed < StakeoutInfo.MIN_DURATION.toMinutes() || parsed > StakeoutInfo.MAX_DURATION.toMinutes()) {
                // a length outside the allowed range, checked before it becomes a Duration, which would overflow
                methodObserver.refused("minutesInRange").observe(Level.INFO);
                errors.add("A stakeout lasts from 1 minute to 4 hours.");
            } else {
                duration = Duration.ofMinutes(parsed);
            }
        } catch (NumberFormatException unreadable) {
            // a minutes field that is not a number: the form says so, and the naturalist types it again
            methodObserver.refused("minutesReadable").observe(Level.INFO);
            errors.add("Say how many minutes you watched.");
        }

        Participant target = null;
        String targetRef = first(form, "targetRef");
        if (targetRef.isBlank()) {
            errors.add("Pick what you watched.");
        } else {
            EntityRef ref = refs.apply(targetRef);
            if (ref == null) {
                errors.add(labelOf(targetRef) + " is not in the catalogue. Pick an organism from the list.");
            } else {
                target = new Participant(ref, null, null);
            }
        }

        List<FindInput> found = new ArrayList<>();
        List<String> foundRefs = all(form, "foundRef");
        List<String> foundKinds = all(form, "foundKind");
        List<String> foundCounts = all(form, "foundCount");
        for (int row = 0; row < foundRefs.size(); row++) {
            if (foundRefs.get(row).isBlank()) {
                continue;
            }
            EntityRef ref = refs.apply(foundRefs.get(row));
            InteractionKind kind = kind(at(foundKinds, row));
            Integer count = positive(at(foundCounts, row).isBlank() ? "1" : at(foundCounts, row));
            if (ref == null) {
                errors.add(labelOf(foundRefs.get(row)) + " is not in the catalogue. Pick an organism from the list.");
            } else if (kind == null) {
                errors.add("Say what " + labelOf(foundRefs.get(row)) + " did at the stakeout.");
            } else if (count == null) {
                errors.add("How many of " + labelOf(foundRefs.get(row)) + " came must be a whole number, 1 or more.");
            } else {
                found.add(new FindInput(ref, kind, count));
            }
        }

        ZoneId zone = zone(form, errors);
        SubZoneName subZone = subZone(form, zone, errors);
        String notes = notes(form, StakeoutInfo.MAX_NOTES_LENGTH, errors);
        if (!errors.isEmpty()) {
            return new Parsed<>(null, List.copyOf(errors));
        }
        return new Parsed<>(new StakeoutInput(startedOn, duration, target, List.copyOf(found), zone, subZone, notes),
                List.of());
    }

    static Parsed<StoryInput> story(MultiValueMap<String, String> form) {
        observer.arguments("story", i -> i.notNull(form, "form")).throwWhenInvalid();
        List<String> errors = new ArrayList<>();
        String title = first(form, "title").strip();
        String body = first(form, "body").strip();
        if (title.isEmpty()) {
            errors.add("Give the story a title.");
        } else if (title.length() > Story.MAX_TITLE_LENGTH) {
            errors.add("The title can be at most " + Story.MAX_TITLE_LENGTH + " characters.");
        }
        if (body.isEmpty()) {
            errors.add("Write the story.");
        } else if (body.length() > Story.MAX_BODY_LENGTH) {
            errors.add("The story can be at most " + Story.MAX_BODY_LENGTH + " characters.");
        }
        List<SightingId> sightings = new ArrayList<>();
        for (String id : all(form, "sighting")) {
            UUID parsed = uuid(id);
            if (parsed == null) {
                errors.add("A linked sighting could not be read.");
            } else {
                sightings.add(SightingId.of(parsed));
            }
        }
        List<StakeoutId> stakeouts = new ArrayList<>();
        for (String id : all(form, "stakeout")) {
            UUID parsed = uuid(id);
            if (parsed == null) {
                errors.add("A linked stakeout could not be read.");
            } else {
                stakeouts.add(StakeoutId.of(parsed));
            }
        }
        if (!errors.isEmpty()) {
            return new Parsed<>(null, List.copyOf(errors));
        }
        return new Parsed<>(new StoryInput(title, body, List.copyOf(sightings), List.copyOf(stakeouts)), List.of());
    }

    /** The sighting ids posted on a story form that read as ids; a form being shown again keeps those it can. */
    static Set<SightingId> readableSightingIds(MultiValueMap<String, String> form) {
        observer.arguments("readableSightingIds", i -> i.notNull(form, "form")).throwWhenInvalid();
        Set<SightingId> ids = new LinkedHashSet<>();
        for (String text : all(form, "sighting")) {
            UUID parsed = uuid(text);
            if (parsed != null) {
                ids.add(SightingId.of(parsed));
            }
        }
        return ids;
    }

    /** The stakeout ids posted on a story form that read as ids; a form being shown again keeps those it can. */
    static Set<StakeoutId> readableStakeoutIds(MultiValueMap<String, String> form) {
        observer.arguments("readableStakeoutIds", i -> i.notNull(form, "form")).throwWhenInvalid();
        Set<StakeoutId> ids = new LinkedHashSet<>();
        for (String text : all(form, "stakeout")) {
            UUID parsed = uuid(text);
            if (parsed != null) {
                ids.add(StakeoutId.of(parsed));
            }
        }
        return ids;
    }

    /**
     * The position a link to an older page names, or null for the newest page: both parts must be there and
     * readable. A link we did not write is counted at INFO and read as the newest page.
     */
    static @Nullable JournalCursor cursor(@Nullable String before, @Nullable String beforeId) {
        if (before == null && beforeId == null) {
            return null;
        }
        MethodObserver methodObserver = observer.forMethod("cursor");
        JournalCursor cursor = null;
        try {
            cursor = new JournalCursor(Instant.parse(before), UUID.fromString(beforeId));
        } catch (RuntimeException unreadable) {
            // a position we did not write (null parts count here too): the newest page is shown
            methodObserver.refused("cursorReadable").observe(Level.INFO);
            return null;
        }
        JournalCursor read = cursor;
        if (methodObserver.arguments(i -> i.criteria(read, "cursor")).observe(Level.INFO).isNotValid()) {
            return null;
        }
        return cursor;
    }

    /** The label of an encoded reference: its name, the last segment. */
    static String labelOf(String encoded) {
        observer.arguments("labelOf", i -> i.notNull(encoded, "encoded")).throwWhenInvalid();
        int cut = encoded.lastIndexOf(SEPARATOR);
        return cut < 0 ? encoded : encoded.substring(cut + 1);
    }

    static String first(MultiValueMap<String, String> form, String field) {
        observer.arguments("first", i -> i
                .notNull(form, "form")
                .notBlank(field, "field")).throwWhenInvalid();
        String value = form.getFirst(field);
        return value == null ? "" : value;
    }

    static List<String> all(MultiValueMap<String, String> form, String field) {
        observer.arguments("all", i -> i
                .notNull(form, "form")
                .notBlank(field, "field")).throwWhenInvalid();
        List<String> values = form.get(field);
        return values == null ? List.of() : values;
    }

    /** Whether the posted form has a participant row that identifies from a photo. */
    static boolean identifies(MultiValueMap<String, String> form) {
        observer.arguments("identifies", i -> i.notNull(form, "form")).throwWhenInvalid();
        List<String> modes = all(form, "participantMode");
        for (int row = 0; row < modes.size(); row++) {
            if (identifying(modes, row)) {
                return true;
            }
        }
        return false;
    }

    /** Whether row {@code row} identifies from a photo; a row that posts no mode searches, as before the toggle. */
    static boolean identifying(List<String> modes, int row) {
        observer.arguments("identifying", i -> i
                .notNull(modes, "modes")
                .atLeast(row, 0, "row"))
                .throwWhenInvalid();
        return JournalViews.ParticipantRow.IDENTIFY.equals(at(modes, row));
    }

    private static void target(String target, List<String> errors) {
        if (target.isEmpty()) {
            errors.add("Say what in the photo to identify.");
        } else if (target.length() > IdentifyRow.MAX_TARGET_LENGTH) {
            errors.add("Say what to identify in at most " + IdentifyRow.MAX_TARGET_LENGTH + " characters.");
        }
    }

    private static String at(List<String> values, int row) {
        return row < values.size() ? values.get(row) : "";
    }

    private static Instant when(MultiValueMap<String, String> form, String field, String missing,
                                List<String> errors) {
        String text = first(form, field).strip();
        if (text.isEmpty()) {
            errors.add(missing);
            return null;
        }
        try {
            return LocalDateTime.parse(text).atZone(JournalSettings.GARDEN).toInstant();
        } catch (DateTimeParseException unreadable) {
            // a date and time the browser should not have sent: the form says so, and the naturalist picks again
            observer.refused("when", "dateTimeReadable").observe(Level.INFO);
            errors.add("That date and time could not be read.");
            return null;
        }
    }

    private static @Nullable Integer count(List<String> counts, int row, List<String> errors) {
        String text = at(counts, row).strip();
        if (text.isEmpty()) {
            return null;
        }
        Integer parsed = positive(text);
        if (parsed == null) {
            errors.add("A count must be a whole number, 1 or more.");
        }
        return parsed;
    }

    private static @Nullable Integer positive(String text) {
        try {
            int parsed = Integer.parseInt(text.strip());
            return parsed >= 1 ? parsed : null;
        } catch (NumberFormatException unreadable) {
            // a count that is not a number: the caller words the refusal
            observer.refused("positive", "countReadable").observe(Level.INFO);
            return null;
        }
    }

    private static @Nullable String stage(List<String> stages, int row, List<String> errors) {
        String text = at(stages, row).strip();
        if (text.isEmpty()) {
            return null;
        }
        if (text.length() > Participant.MAX_STAGE_LENGTH) {
            errors.add("A life stage can be at most " + Participant.MAX_STAGE_LENGTH + " characters.");
        }
        return text;
    }

    private static @Nullable InteractionKind kind(String text) {
        for (InteractionKind kind : InteractionKind.values()) {
            if (kind.name().equals(text)) {
                return kind;
            }
        }
        return null;
    }

    /** A zone id as the garden writes it, or empty when the text is not one; counted at INFO as any unreadable id. */
    static Optional<ZoneId> zoneId(@Nullable String text) {
        if (observer.arguments("zoneId", i -> i
                .notNull(text, "text"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Optional.empty();
        }
        UUID id = uuid(text);
        return id == null ? Optional.empty() : Optional.of(ZoneId.of(id));
    }

    private static @Nullable ZoneId zone(MultiValueMap<String, String> form, List<String> errors) {
        String text = first(form, "zone").strip();
        if (text.isEmpty()) {
            return null;
        }
        UUID id = uuid(text);
        if (id == null) {
            // not an id the garden could hold: refused in the words an unknown zone is
            errors.add(UNKNOWN_ZONE_REFUSAL);
            return null;
        }
        return ZoneId.of(id);
    }

    private static @Nullable SubZoneName subZone(MultiValueMap<String, String> form, @Nullable ZoneId zone,
                                                 List<String> errors) {
        String text = first(form, "subZone").strip();
        if (text.isEmpty()) {
            return null;
        }
        if (!SLUG.matcher(text).matches()) {
            errors.add("A sub-zone is written in lowercase letters, digits and hyphens, like backyard-north.");
            return null;
        }
        if (zone == null) {
            errors.add("Name the zone a sub-zone belongs to.");
            return null;
        }
        return SubZoneName.of(text);
    }

    private static @Nullable String notes(MultiValueMap<String, String> form, int max, List<String> errors) {
        String text = first(form, "notes").strip();
        if (text.isEmpty()) {
            return null;
        }
        if (text.length() > max) {
            errors.add("Notes can be at most " + max + " characters.");
        }
        return text;
    }

    /** An entry id as posted, or null when it is not a UUIDv7 (every journal id is one): the caller words the refusal. */
    private static @Nullable UUID uuid(String text) {
        MethodObserver methodObserver = observer.forMethod("uuid");
        UUID parsed;
        try {
            parsed = UUID.fromString(text.strip());
        } catch (IllegalArgumentException unreadable) {
            methodObserver.refused("uuidReadable").observe(Level.INFO);
            return null;
        }
        if (parsed.version() != 7) {
            methodObserver.refused("uuidVersion7").observe(Level.INFO);
            return null;
        }
        return parsed;
    }
}
