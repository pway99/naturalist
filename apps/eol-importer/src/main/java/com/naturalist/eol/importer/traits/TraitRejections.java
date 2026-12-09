package com.naturalist.eol.importer.traits;

import com.naturalist.observability.Level;
import com.naturalist.observability.Metric;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * What one traits load left out, and what it added that the CSV set lacked: every rejected row counted by reason
 * through the Observer (constraint {@link Reason#constraint()}, scope {@code TraitRejections.reject}) and the counter
 * {@code eol.import.traits.rejected} tagged {@code reason}, with its first {@value #EXAMPLES} rows kept for the
 * report; the rows read per file; and, per resource, the records exported against the records imported whole.
 * Nothing is dropped silently.
 */
public final class TraitRejections {

    static final int EXAMPLES = 5;
    /** The resource key of a record whose resource id is blank or unreadable. */
    static final String NO_RESOURCE = "(none)";

    private static final Observer observer = Observer.forClass(TraitRejections.class);

    /** Why a row is left out. */
    public enum Reason {
        /** An {@code eol_pk} that is neither {@code R<n>-PK<n>} nor 32 hex (a metadata pk: not {@code Word-<n>}). */
        BAD_PK("bad-pk"),
        /** A page id that is not a number. */
        BAD_PAGE_ID("bad-page-id"),
        /** A record on no page. */
        NO_PAGE("no-page"),
        /** A record with no resource id, or one that is not a positive number: it cannot be attributed. */
        NO_RESOURCE("no-resource"),
        /** A record or metadata with no predicate, or a {@code terms.csv} row with no URI. */
        NO_PREDICATE("no-predicate"),
        /** A record or metadata with no value: no term, page, measurement or text. */
        NO_VALUE("no-value"),
        /** A node the export could not read on the store's broken chains ({@code unreadable.csv}). */
        UNREADABLE("unreadable"),
        /** A measurement whose normalised value is not a number. */
        UNPARSEABLE_NORMAL_MEASUREMENT("unparseable-normal-measurement"),
        /** Metadata no imported record points to: not loaded. */
        METADATA_WITHOUT_RECORD("metadata-without-record"),
        /** An inherited-record link to a record that was not imported. */
        INFERRED_WITHOUT_RECORD("inferred-without-record"),
        /** A people or metadata link whose record (or metadata) was not imported. */
        LINK_WITHOUT_RECORD("link-without-record"),
        /** A people link whose role is not compiler, contributor or determined_by, or that names no term. */
        BAD_ROLE("bad-role"),
        /** A {@code resources.csv} row whose id is not a positive number. */
        BAD_RESOURCE_ID("bad-resource-id"),
        /** A broader-term link to a term that is not in the release. */
        PARENT_WITHOUT_TERM("parent-without-term");

        private final String constraint;

        Reason(String constraint) {
            this.constraint = constraint;
        }

        public String constraint() {
            return constraint;
        }
    }

    /** What the load supplied that the CSV set lacked; counted like a rejection, never refused. */
    public enum Addition {
        /** A term URI a record uses that {@code terms.csv} lacks: added without a label. */
        ADDED_TERM("added-term"),
        /** A resource id a record uses that {@code resources.csv} lacks: added as a placeholder. */
        PLACEHOLDER_RESOURCE("placeholder-resource");

        private final String constraint;

        Addition(String constraint) {
            this.constraint = constraint;
        }

        public String constraint() {
            return constraint;
        }
    }

    /** A value the load changed or an entry it skipped while keeping its row (or file); counted, at WARN. */
    public enum Change {
        /** A {@code terms.csv} kind that is not blank and not one of the four: the term is kept with no kind. */
        UNKNOWN_TERM_KIND("unknown-term-kind"),
        /** A {@code trait_metadata.csv} position that is not blank and not an int: the link is kept, ordered last. */
        BAD_POSITION("bad-position"),
        /** An entry of EOL's {@code resources.json} without a usable id: its partner is not read. */
        RESOURCE_ENTRY_WITHOUT_ID("resource-entry-without-id");

        private final String constraint;

        Change(String constraint) {
            this.constraint = constraint;
        }

        public String constraint() {
            return constraint;
        }
    }

    /** One resource's records: exported (whole or not), imported whole, and rejected by reason. */
    public static final class ResourceTally {
        private long exported;
        private long whole;
        private final Map<Reason, Long> rejected = new EnumMap<>(Reason.class);

        public long exported() {
            return exported;
        }

        public long whole() {
            return whole;
        }

        public Map<Reason, Long> rejected() {
            return Collections.unmodifiableMap(rejected);
        }
    }

    private final Map<TraitCsvSet.File, Long> read = new EnumMap<>(TraitCsvSet.File.class);
    private final Map<Reason, Long> rejected = new EnumMap<>(Reason.class);
    private final Map<Reason, Map<TraitCsvSet.File, Long>> rejectedByFile = new EnumMap<>(Reason.class);
    private final Map<Reason, List<String>> examples = new EnumMap<>(Reason.class);
    private final Map<Addition, Long> added = new EnumMap<>(Addition.class);
    private final Map<Change, Long> changed = new EnumMap<>(Change.class);
    private final Map<Change, List<String>> changedExamples = new EnumMap<>(Change.class);
    private final Map<Addition, List<String>> addedExamples = new EnumMap<>(Addition.class);
    private final Map<String, ResourceTally> resources = new TreeMap<>();

    /** Counts a row read from {@code file}. */
    void countRead(TraitCsvSet.File file) {
        read.merge(file, 1L, Long::sum);
    }

    /** Counts a record of {@code resource} (its id as exported, or null) seen in {@code traits.csv}. */
    void exported(@Nullable String resource) {
        tally(resource).exported++;
    }

    /** Counts a record of {@code resource} that passed every check. */
    void whole(@Nullable String resource) {
        tally(resource).whole++;
    }

    /** Leaves out a row of {@code file} for {@code reason}; {@code resource} is the record's, when it has one. */
    void reject(Reason reason, TraitCsvSet.File file, String example, @Nullable String resource) {
        observer.refused("reject", reason.constraint()).observe(Level.WARN);
        Metric.counter("eol.import.traits.rejected").tag("reason", reason.constraint()).incrementCounter();
        rejected.merge(reason, 1L, Long::sum);
        rejectedByFile.computeIfAbsent(reason, r -> new EnumMap<>(TraitCsvSet.File.class)).merge(file, 1L, Long::sum);
        List<String> kept = examples.computeIfAbsent(reason, r -> new ArrayList<>());
        if (kept.size() < EXAMPLES) {
            kept.add(example);
        }
        if (file == TraitCsvSet.File.TRAITS) {
            tally(resource).rejected.merge(reason, 1L, Long::sum);
        }
    }

    /** Counts something the load supplied, as {@code addition} says. */
    void add(Addition addition, String example) {
        observer.refused("add", addition.constraint()).observe(Level.INFO);
        Metric.counter("eol.import.traits.added").tag("addition", addition.constraint()).incrementCounter();
        added.merge(addition, 1L, Long::sum);
        List<String> kept = addedExamples.computeIfAbsent(addition, a -> new ArrayList<>());
        if (kept.size() < EXAMPLES) {
            kept.add(example);
        }
    }

    /** Counts a value changed, or an entry skipped, as {@code change} says. */
    void change(Change change, String example) {
        observer.refused("change", change.constraint()).observe(Level.WARN);
        Metric.counter("eol.import.traits.changed").tag("change", change.constraint()).incrementCounter();
        changed.merge(change, 1L, Long::sum);
        List<String> kept = changedExamples.computeIfAbsent(change, c -> new ArrayList<>());
        if (kept.size() < EXAMPLES) {
            kept.add(example);
        }
    }

    private ResourceTally tally(@Nullable String resource) {
        return resources.computeIfAbsent(resource == null ? NO_RESOURCE : resource, r -> new ResourceTally());
    }

    public long read(TraitCsvSet.File file) {
        return read.getOrDefault(file, 0L);
    }

    public long rejected(Reason reason) {
        return rejected.getOrDefault(reason, 0L);
    }

    public long rejected(Reason reason, TraitCsvSet.File file) {
        return rejectedByFile.getOrDefault(reason, Map.of()).getOrDefault(file, 0L);
    }

    public long rejectedTotal() {
        return rejected.values().stream().mapToLong(Long::longValue).sum();
    }

    public List<String> examples(Reason reason) {
        return Collections.unmodifiableList(examples.getOrDefault(reason, List.of()));
    }

    public long added(Addition addition) {
        return added.getOrDefault(addition, 0L);
    }

    public List<String> examples(Addition addition) {
        return Collections.unmodifiableList(addedExamples.getOrDefault(addition, List.of()));
    }

    public long changed(Change change) {
        return changed.getOrDefault(change, 0L);
    }

    public List<String> examples(Change change) {
        return Collections.unmodifiableList(changedExamples.getOrDefault(change, List.of()));
    }

    /** Per resource id as exported (or {@value #NO_RESOURCE}), most records first. */
    public Map<String, ResourceTally> byResource() {
        Map<String, ResourceTally> sorted = new LinkedHashMap<>();
        resources.entrySet().stream()
                .sorted((a, b) -> Long.compare(b.getValue().exported, a.getValue().exported))
                .forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return sorted;
    }
}
