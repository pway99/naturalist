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
 * Reads the journal's forms. A form posts plain strings, which Spring binds to one of the three form records. A form's
 * invariants say which fields are wrong on their own, for the metrics; its {@code read} turns the texts into the values
 * a command takes, or into the sentences that tell the naturalist what to fix. It never throws on what a visitor typed,
 * and it says what is wrong in words: no constraint name leaves it. The zone stakeout's form ({@link ZoneStakeoutForm})
 * is read the same way, with the field readers here, but is built from the raw posted values.
 *
 * <p>An organism travels through a form as one string, {@code domain|rank|name}, which the controller's codec
 * turns back into the typed reference.
 */
final class JournalForms {

    private static final String SEPARATOR = "|";

    private static final Observer observer = Observer.forClass(JournalForms.class);

    private static final Pattern SLUG = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*");

    /** The refusal of a zone, or sub-zone, the garden does not have: the form's own and the command's alike. */
    static final String UNKNOWN_ZONE_REFUSAL = "That zone, or sub-zone, is not one the garden has.";

    /** The refusal of a second identify row: one identification per save. */
    static final String ONE_IDENTIFY_REFUSAL =
            "Identify one organism per save. Add the others by editing the sighting.";

    private JournalForms() {
    }

    /**
     * The sighting form as posted: texts, and one entry per row for a field a row repeats. A field that was not posted
     * is null, and is read as empty. {@code identifyTarget} is posted by each row that identifies; only one row may.
     */
    record SightingForm(@Nullable String observedOn, @Nullable List<String> participantRef,
                        @Nullable List<String> participantCount, @Nullable List<String> participantStage,
                        @Nullable List<String> participantMode, @Nullable List<String> identifyTarget,
                        @Nullable List<String> interactionSubject, @Nullable List<String> interactionKind,
                        @Nullable List<String> interactionObject, @Nullable String zone, @Nullable String subZone,
                        @Nullable String notes) implements Request {

        /** What the first row that identifies asks to identify; empty when none says. */
        String target() {
            return at(rows(identifyTarget), 0);
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notBlank(observedOn, "observedOn")
                    .maxLength(text(notes).strip(), Sighting.MAX_NOTES_LENGTH, "notes")
                    .noNullElements(participantRef, "participantRef")
                    .noNullElements(participantCount, "participantCount")
                    .noNullElements(participantStage, "participantStage")
                    .noNullElements(participantMode, "participantMode")
                    .noNullElements(identifyTarget, "identifyTarget")
                    .noNullElements(interactionSubject, "interactionSubject")
                    .noNullElements(interactionKind, "interactionKind")
                    .noNullElements(interactionObject, "interactionObject");
        }

        /** Whether the form has a participant row that identifies from a photo. */
        boolean identifies() {
            List<String> modes = rows(participantMode);
            for (int row = 0; row < modes.size(); row++) {
                if (identifying(modes, row)) {
                    return true;
                }
            }
            return false;
        }

        Parsed<SightingInput> read(Function<String, EntityRef> refs) {
            observer.arguments("read", i -> i
                    .notNull(refs, "refs")).throwWhenInvalid();
            List<String> errors = new ArrayList<>();
            Instant observed = when(text(observedOn), "Say when you saw it.", errors);

            List<Participant> participants = new ArrayList<>();
            Set<EntityRef> seen = new HashSet<>();
            List<String> encoded = rows(participantRef);
            List<String> counts = rows(participantCount);
            List<String> stages = rows(participantStage);
            List<String> modes = rows(participantMode);
            IdentifyInput identify = null;
            int identifyRows = 0;
            for (int row = 0; row < Math.max(encoded.size(), modes.size()); row++) {
                if (identifying(modes, row)) {
                    identifyRows++;
                    identify = new IdentifyInput(target().strip(), count(counts, row, errors),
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
                JournalForms.target(identify.target(), errors);
            }
            if (participants.isEmpty() && identifyRows == 0
                    && errors.stream().noneMatch(error -> error.contains("catalogue"))) {
                errors.add("Add at least one organism.");
            }

            List<Interaction> interactions = new ArrayList<>();
            List<String> subjects = rows(interactionSubject);
            List<String> kinds = rows(interactionKind);
            List<String> objects = rows(interactionObject);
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

            ZoneId in = JournalForms.zone(text(zone), errors);
            SubZoneName part = JournalForms.subZone(text(subZone), in, errors);
            String said = JournalForms.notes(text(notes), Sighting.MAX_NOTES_LENGTH, errors);
            if (!errors.isEmpty()) {
                return new Parsed<>(null, List.copyOf(errors));
            }
            return new Parsed<>(new SightingInput(observed, List.copyOf(participants), List.copyOf(interactions),
                    in, part, said, identify), List.of());
        }
    }

    /** The stakeout form as posted, read as {@link SightingForm} is. */
    record StakeoutForm(@Nullable String startedOn, @Nullable String minutes, @Nullable String targetRef,
                        @Nullable List<String> foundRef, @Nullable List<String> foundKind,
                        @Nullable List<String> foundCount, @Nullable String zone, @Nullable String subZone,
                        @Nullable String notes) implements Request {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notBlank(startedOn, "startedOn")
                    .notBlank(minutes, "minutes")
                    .notBlank(targetRef, "targetRef")
                    .maxLength(text(notes).strip(), StakeoutInfo.MAX_NOTES_LENGTH, "notes")
                    .noNullElements(foundRef, "foundRef")
                    .noNullElements(foundKind, "foundKind")
                    .noNullElements(foundCount, "foundCount");
        }

        Parsed<StakeoutInput> read(Function<String, EntityRef> refs) {
            MethodObserver methodObserver = observer.forMethod("read");
            methodObserver.arguments(i -> i
                    .notNull(refs, "refs")).throwWhenInvalid();
            List<String> errors = new ArrayList<>();
            Instant started = when(text(startedOn), "Say when the stakeout began.", errors);

            Duration duration = JournalForms.duration(text(minutes), methodObserver, errors);

            Participant target = null;
            String watched = text(targetRef);
            if (watched.isBlank()) {
                errors.add("Pick what you watched.");
            } else {
                EntityRef ref = refs.apply(watched);
                if (ref == null) {
                    errors.add(labelOf(watched) + " is not in the catalogue. Pick an organism from the list.");
                } else {
                    target = new Participant(ref, null, null);
                }
            }

            List<FindInput> found = new ArrayList<>();
            List<String> foundRefs = rows(foundRef);
            List<String> foundKinds = rows(foundKind);
            List<String> foundCounts = rows(foundCount);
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

            ZoneId in = JournalForms.zone(text(zone), errors);
            SubZoneName part = JournalForms.subZone(text(subZone), in, errors);
            String said = JournalForms.notes(text(notes), StakeoutInfo.MAX_NOTES_LENGTH, errors);
            if (!errors.isEmpty()) {
                return new Parsed<>(null, List.copyOf(errors));
            }
            return new Parsed<>(new StakeoutInput(started, duration, target, List.copyOf(found), in, part, said),
                    List.of());
        }
    }

    /** The story form as posted, read as {@link SightingForm} is; {@code sighting} and {@code stakeout} are linked ids. */
    record StoryForm(@Nullable String title, @Nullable String body, @Nullable List<String> sighting,
                     @Nullable List<String> stakeout) implements Request {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notBlank(title, "title")
                    .maxLength(text(title).strip(), Story.MAX_TITLE_LENGTH, "title")
                    .notBlank(body, "body")
                    .maxLength(text(body).strip(), Story.MAX_BODY_LENGTH, "body")
                    .noNullElements(sighting, "sighting")
                    .noNullElements(stakeout, "stakeout");
        }

        Parsed<StoryInput> read() {
            List<String> errors = new ArrayList<>();
            String heading = text(title).strip();
            String story = text(body).strip();
            if (heading.isEmpty()) {
                errors.add("Give the story a title.");
            } else if (heading.length() > Story.MAX_TITLE_LENGTH) {
                errors.add("The title can be at most " + Story.MAX_TITLE_LENGTH + " characters.");
            }
            if (story.isEmpty()) {
                errors.add("Write the story.");
            } else if (story.length() > Story.MAX_BODY_LENGTH) {
                errors.add("The story can be at most " + Story.MAX_BODY_LENGTH + " characters.");
            }
            List<SightingId> sightings = new ArrayList<>();
            for (String id : rows(sighting)) {
                UUID parsed = uuid(id);
                if (parsed == null) {
                    errors.add("A linked sighting could not be read.");
                } else {
                    sightings.add(SightingId.of(parsed));
                }
            }
            List<StakeoutId> stakeouts = new ArrayList<>();
            for (String id : rows(stakeout)) {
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
            return new Parsed<>(new StoryInput(heading, story, List.copyOf(sightings), List.copyOf(stakeouts)), List.of());
        }

        /** The sighting ids posted on a story form that read as ids; a form being shown again keeps those it can. */
        Set<SightingId> readableSightingIds() {
            Set<SightingId> ids = new LinkedHashSet<>();
            for (String text : rows(sighting)) {
                UUID parsed = uuid(text);
                if (parsed != null) {
                    ids.add(SightingId.of(parsed));
                }
            }
            return ids;
        }

        /** The stakeout ids posted on a story form that read as ids; a form being shown again keeps those it can. */
        Set<StakeoutId> readableStakeoutIds() {
            Set<StakeoutId> ids = new LinkedHashSet<>();
            for (String text : rows(stakeout)) {
                UUID parsed = uuid(text);
                if (parsed != null) {
                    ids.add(StakeoutId.of(parsed));
                }
            }
            return ids;
        }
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
            observer.arguments("findsOf", i -> i
                    .entityId(stakeout, "stakeout"))
                    .throwWhenInvalid();
            return finds.stream().map(find -> find.of(stakeout)).toList();
        }
    }

    /** One row of the finds a stakeout form names: what came, how it met the target, and how many. */
    record FindInput(EntityRef subject, InteractionKind kind, Integer count) {

        private StakeoutFind of(StakeoutId stakeout) {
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

    /**
     * The position a link to an older page names, or null for the newest page. A link with one part of the two, or with
     * one that cannot be read, is counted at INFO and names none. Whoever asked checks the position.
     */
    static @Nullable JournalCursor cursor(@Nullable String before, @Nullable String beforeId) {
        MethodObserver methodObserver = observer.forMethod("cursor");
        if (methodObserver.arguments(i -> i
                .isTrue((before == null) == (beforeId == null), "bothParts"))
                .observe(Level.INFO)
                .isNotValid() || before == null) {
            return null;
        }
        try {
            return new JournalCursor(Instant.parse(before), UUID.fromString(beforeId));
        } catch (RuntimeException unreadable) {
            // a position we did not write: the newest page is shown
            methodObserver.refused("cursorReadable").observe(Level.INFO);
            return null;
        }
    }

    /** A reference as the forms post it: {@code domain|rank|name}. */
    static String posted(EntityRef ref, String rank) {
        observer.arguments("posted", i -> i
                .valueObject(ref, "ref")
                .notBlank(rank, "rank"))
                .throwWhenInvalid();
        return ref.domain().value() + SEPARATOR + rank + SEPARATOR + ref.displayLabel();
    }

    /** The label of an encoded reference: its name, the last segment. */
    static String labelOf(String encoded) {
        observer.arguments("labelOf", i -> i.notNull(encoded, "encoded")).throwWhenInvalid();
        int cut = encoded.lastIndexOf(SEPARATOR);
        return cut < 0 ? encoded : encoded.substring(cut + 1);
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

    /** A field as posted; one that was not posted reads as empty. */
    static String text(@Nullable String posted) {
        return posted == null ? "" : posted;
    }

    /** A repeated field as posted, one entry per row; one that was not posted has no rows. */
    private static List<String> rows(@Nullable List<String> posted) {
        return posted == null ? List.of() : posted;
    }

    private static String at(List<String> values, int row) {
        return row < values.size() ? values.get(row) : "";
    }

    /** The minutes posted, as a stakeout's length; {@code methodObserver} is the reading form's, which counts. */
    static @Nullable Duration duration(String posted, MethodObserver methodObserver, List<String> errors) {
        observer.arguments("duration", i -> i
                .notNull(posted, "posted")
                .notNull(methodObserver, "methodObserver")
                .notNull(errors, "errors"))
                .throwWhenInvalid();
        try {
            long parsed = Long.parseLong(posted.trim());
            if (parsed < StakeoutInfo.MIN_DURATION.toMinutes() || parsed > StakeoutInfo.MAX_DURATION.toMinutes()) {
                // a length outside the allowed range, checked before it becomes a Duration, which would overflow
                methodObserver.refused("minutesInRange").observe(Level.INFO);
                errors.add("A stakeout lasts from 1 minute to 4 hours.");
                return null;
            }
            return Duration.ofMinutes(parsed);
        } catch (NumberFormatException unreadable) {
            // a minutes field that is not a number: the form says so, and the naturalist types it again
            methodObserver.refused("minutesReadable").observe(Level.INFO);
            errors.add("Say how many minutes you watched.");
            return null;
        }
    }

    static @Nullable Instant when(String posted, String missing, List<String> errors) {
        observer.arguments("when", i -> i
                .notNull(posted, "posted")
                .notNull(missing, "missing")
                .notNull(errors, "errors"))
                .throwWhenInvalid();
        String text = posted.strip();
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

    static @Nullable Integer positive(String text) {
        observer.arguments("positive", i -> i
                .notNull(text, "text"))
                .throwWhenInvalid();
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

    static @Nullable ZoneId zone(String posted, List<String> errors) {
        observer.arguments("zone", i -> i
                .notNull(posted, "posted")
                .notNull(errors, "errors"))
                .throwWhenInvalid();
        String text = posted.strip();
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

    static @Nullable SubZoneName subZone(String posted, @Nullable ZoneId zone, List<String> errors) {
        observer.arguments("subZone", i -> i
                .notNull(posted, "posted")
                .notNull(errors, "errors"))
                .throwWhenInvalid();
        String text = posted.strip();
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

    static @Nullable String notes(String posted, int max, List<String> errors) {
        observer.arguments("notes", i -> i
                .notNull(posted, "posted")
                .notNull(errors, "errors"))
                .throwWhenInvalid();
        String text = posted.strip();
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
