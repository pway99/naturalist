package com.naturalist.ecology.console;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.Request;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.ecology.journal.Found;
import com.naturalist.ecology.journal.LookedWhere;
import com.naturalist.ecology.journal.StakeoutFind;
import com.naturalist.ecology.journal.StakeoutInfo;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.IntStream;

/**
 * The zone stakeout form as posted: texts, and one {@link Row} for each thing seen. It is read from the raw posted
 * values, so no text is split at a comma. Its invariants say which fields are wrong on their own, for the metrics; its
 * {@code read} turns the texts into the values a command takes, or into the sentences that tell the naturalist what to
 * fix, as {@link JournalForms} does.
 */
record ZoneStakeoutForm(String startedOn, String minutes, String zone, String subZone, String notes,
                        List<Row> rows) implements Request {

    private static final Observer observer = Observer.forClass(ZoneStakeoutForm.class);

    /** One row as posted: words, the picked organism, what was typed to search for it, where, and how many. */
    record Row(String words, String ref, String typed, String where, String count) {

        /** Whether nothing was said in the row, which is then ignored. */
        boolean blank() {
            return words.isBlank() && ref.isBlank() && typed.isBlank() && where.isBlank() && count.isBlank();
        }
    }

    /** The form of the posted values; a field that was not posted reads as empty. */
    static ZoneStakeoutForm of(MultiValueMap<String, String> posted) {
        observer.arguments("of", i -> i
                .notNull(posted, "posted"))
                .throwWhenInvalid();
        List<String> words = all(posted, "spottedWords");
        List<String> refs = all(posted, "spottedRef");
        List<String> typed = all(posted, "spottedTyped");
        List<String> where = all(posted, "spottedWhere");
        List<String> counts = all(posted, "spottedCount");
        int size = Math.max(words.size(), Math.max(refs.size(),
                Math.max(typed.size(), Math.max(where.size(), counts.size()))));
        List<Row> rows = IntStream.range(0, size)
                .mapToObj(row -> new Row(at(words, row), at(refs, row), at(typed, row), at(where, row),
                        at(counts, row)))
                .toList();
        return new ZoneStakeoutForm(first(posted, "startedOn"), first(posted, "minutes"), first(posted, "zone"),
                first(posted, "subZone"), first(posted, "notes"), rows);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(startedOn, "startedOn")
                .notBlank(minutes, "minutes")
                .notBlank(zone, "zone")
                .maxLength(notes.strip(), StakeoutInfo.MAX_NOTES_LENGTH, "notes")
                .noNullElements(rows, "rows");
    }

    JournalForms.Parsed<Input> read(Function<String, EntityRef> refs) {
        MethodObserver methodObserver = observer.forMethod("read");
        methodObserver.arguments(i -> i
                .notNull(refs, "refs"))
                .throwWhenInvalid();
        List<String> errors = new ArrayList<>();
        Instant started = JournalForms.when(startedOn, "Say when the stakeout began.", errors);
        Duration duration = JournalForms.duration(minutes, methodObserver, errors);

        ZoneId in = null;
        SubZoneName part = null;
        if (zone.isBlank()) {
            errors.add("Pick the zone you watched.");
        } else {
            in = JournalForms.zone(zone, errors);
            part = JournalForms.subZone(subZone, in, errors);
        }

        List<Seen> finds = new ArrayList<>();
        Set<List<Object>> listed = new HashSet<>();
        for (Row row : rows) {
            if (row.blank()) {
                continue;
            }
            Seen seen = seen(row, refs, errors);
            if (seen == null) {
                continue;
            }
            if (listed.add(Arrays.asList(seen.subject(), seen.words(), seen.where()))) {
                finds.add(seen);
            } else {
                errors.add("You listed \"" + seen.label()
                        + "\" twice in the same place. Keep one and change how many.");
            }
        }

        String said = JournalForms.notes(notes, StakeoutInfo.MAX_NOTES_LENGTH, errors);
        if (!errors.isEmpty()) {
            return new JournalForms.Parsed<>(null, List.copyOf(errors));
        }
        return new JournalForms.Parsed<>(new Input(started, duration, in, part, said, List.copyOf(finds)), List.of());
    }

    /** One row that says something, or null when it cannot be saved, with why added to {@code errors}. */
    private static @Nullable Seen seen(Row row, Function<String, EntityRef> refs, List<String> errors) {
        int before = errors.size();
        String words = row.words().strip();
        String picked = row.ref().strip();
        String typed = row.typed().strip();
        EntityRef subject = null;
        if (!picked.isEmpty()) {
            subject = refs.apply(picked);
            if (subject == null) {
                errors.add(JournalForms.labelOf(picked) + " is not in the catalogue. Pick an organism from the list.");
            }
        } else if (!typed.isEmpty()) {
            // a name typed and not picked is refused even beside words, so it is not lost without a word
            errors.add("Pick \"" + typed + "\" from the list, or "
                    + (words.isEmpty() ? "put it in your own words." : "clear it and keep your own words."));
        } else if (words.isEmpty()) {
            errors.add("Say what you saw, in your own words or by its name.");
        }
        if (words.length() > Found.Spotted.MAX_WORDS_LENGTH) {
            errors.add("Your words for something you saw can be at most " + Found.Spotted.MAX_WORDS_LENGTH
                    + " characters.");
        }
        LookedWhere where = where(row.where().strip(), errors);
        String count = row.count().strip();
        Integer number = count.isEmpty() ? null : JournalForms.positive(count);
        if (!count.isEmpty() && number == null) {
            errors.add("How many you saw must be a whole number, 1 or more, or left blank.");
        }
        return errors.size() > before ? null : new Seen(subject, words.isEmpty() ? null : words, where, number);
    }

    /** The place picked, null when none was; a value the form does not offer is counted at INFO and refused. */
    private static @Nullable LookedWhere where(String posted, List<String> errors) {
        if (posted.isEmpty()) {
            return null;
        }
        for (LookedWhere where : LookedWhere.values()) {
            if (where.name().equals(posted)) {
                return where;
            }
        }
        observer.refused("where", "placeOffered").observe(Level.INFO);
        errors.add("Pick where you looked from the list.");
        return null;
    }

    private static List<String> all(MultiValueMap<String, String> posted, String name) {
        return Objects.requireNonNullElse(posted.get(name), List.of());
    }

    private static String first(MultiValueMap<String, String> posted, String name) {
        return Objects.requireNonNullElse(posted.getFirst(name), "");
    }

    private static String at(List<String> values, int row) {
        return row < values.size() ? Objects.requireNonNullElse(values.get(row), "") : "";
    }

    record Input(Instant startedOn, Duration duration, ZoneId zone, @Nullable SubZoneName subZone,
                 @Nullable String notes, List<Seen> finds) {

        /** The finds as entities of the stakeout, each with a new id. */
        List<StakeoutFind> findsOf(StakeoutId stakeout) {
            observer.arguments("findsOf", i -> i
                    .entityId(stakeout, "stakeout"))
                    .throwWhenInvalid();
            return finds.stream()
                    .map(find -> StakeoutFind.spotted(stakeout, find.subject(), find.words(), find.where(),
                            find.count()))
                    .toList();
        }
    }

    /** One readable row: something spotted, named, described or both. */
    record Seen(@Nullable EntityRef subject, @Nullable String words, @Nullable LookedWhere where,
                @Nullable Integer count) {

        /** What a sentence about the row calls it: its name, else its words. */
        private String label() {
            return subject == null ? words : subject.displayLabel().replace('-', ' ');
        }
    }
}
