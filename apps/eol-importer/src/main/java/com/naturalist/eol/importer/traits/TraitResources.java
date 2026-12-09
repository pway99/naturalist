package com.naturalist.eol.importer.traits;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.authority.eol.traits.EolLicence;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * What a resource row takes from outside the CSV set: the partner and its homepage from EOL's resource list
 * ({@code resources.json}, saved from eol.org), and the licence from the licences file. Both are small (about a
 * thousand resources) and read whole. A resource the licences file does not name is {@code unknown}, origin
 * {@code NONE}, with no Zenodo record: part 2's licence script fills the file.
 *
 * <p>The licences file is tab-separated with a header; its columns are found by name: {@code resource_id},
 * {@code licence} (an SPDX-style id such as {@code cc-by-4.0}), {@code origin} ({@code ZENODO} or {@code CURATED}),
 * and, optional, {@code zenodo_record} (the resource's own Zenodo record) and {@code note}. Both files are checked
 * before the database is touched; a malformed one is refused whole.
 */
public final class TraitResources {

    private static final Set<String> HOME_SCHEMES = Set.of("http://", "https://");
    private static final Set<String> LICENCE_ORIGINS = Set.of(EolLicence.Origin.ZENODO.name(),
            EolLicence.Origin.CURATED.name());
    private static final Observer observer = Observer.forClass(TraitResources.class);

    /** EOL's partner for a resource, and the partner's homepage when it is a web link. */
    public record Partner(@Nullable String name, @Nullable String home) {
    }

    /** A resource's licence, where it came from, and its Zenodo record. */
    public record Licence(String licence, String origin, @Nullable String zenodoRecord) {

        static final Licence UNKNOWN = new Licence(NamedValues.value(EolLicence.UNKNOWN), EolLicence.Origin.NONE.name(), null);
    }

    private final Map<Integer, Partner> partners;
    private final Map<Integer, Licence> licences;

    private TraitResources(Map<Integer, Partner> partners, Map<Integer, Licence> licences) {
        this.partners = partners;
        this.licences = licences;
    }

    /**
     * Reads {@code resourcesJson} and, when given, {@code licencesFile}; a resource-list entry without a usable id is
     * counted in {@code tally} and skipped.
     */
    public static TraitResources read(Path resourcesJson, @Nullable Path licencesFile, TraitRejections tally) {
        MethodObserver methodObserver = observer.forMethod("read");
        methodObserver.arguments(i -> i
                .notNull(resourcesJson, "resourcesJson")
                .notNull(tally, "tally"))
                .throwWhenInvalid();
        return new TraitResources(partners(resourcesJson, methodObserver, tally),
                licencesFile == null ? Map.of() : licences(licencesFile, methodObserver));
    }

    public Partner partner(int resourceId) {
        return partners.getOrDefault(resourceId, new Partner(null, null));
    }

    public Licence licence(int resourceId) {
        return licences.getOrDefault(resourceId, Licence.UNKNOWN);
    }

    private static Map<Integer, Partner> partners(Path file, MethodObserver methodObserver, TraitRejections tally) {
        JsonNode root;
        try {
            root = new ObjectMapper().readTree(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            methodObserver.noticeError("resourcesRead", e, Handling.WRAPPED);
            throw new UncheckedIOException("Cannot read EOL's resource list " + file, e);
        }
        JsonNode list = root == null ? null : root.path("resources");
        methodObserver.state(s -> s
                .isTrue(list != null && list.isArray(), "resourceListIsAnArray"))
                .throwWhenInvalid(() -> new IllegalArgumentException(file + " holds no \"resources\" array: is it"
                        + " EOL's resources.json? Nothing was changed."));
        Map<Integer, Partner> partners = new HashMap<>();
        for (JsonNode resource : list) {
            JsonNode id = resource.path("id");
            if (!id.canConvertToInt()) {
                String entry = resource.toString();
                tally.change(TraitRejections.Change.RESOURCE_ENTRY_WITHOUT_ID, "resources.json: "
                        + (entry.length() > 200 ? entry.substring(0, 200) + "…" : entry));
                continue;
            }
            JsonNode partner = resource.path("partner");
            String home = text(partner.path("homepage_url"));
            boolean link = home != null && HOME_SCHEMES.stream().anyMatch(home.toLowerCase(Locale.ROOT)::startsWith);
            partners.putIfAbsent(id.asInt(), new Partner(text(partner.path("name")), link ? home : null));
        }
        return partners;
    }

    private static @Nullable String text(JsonNode node) {
        return node.isTextual() && !node.asText().isBlank() ? node.asText() : null;
    }

    private static Map<Integer, Licence> licences(Path file, MethodObserver methodObserver) {
        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            methodObserver.noticeError("licencesRead", e, Handling.WRAPPED);
            throw new UncheckedIOException("Cannot read the licences file " + file, e);
        }
        List<String> header = lines.isEmpty() ? List.of() : List.of(lines.get(0).strip().split("\t", -1));
        int id = header.indexOf("resource_id");
        int licence = header.indexOf("licence");
        int origin = header.indexOf("origin");
        int zenodo = header.indexOf("zenodo_record");
        methodObserver.state(s -> s
                .isTrue(id >= 0 && licence >= 0 && origin >= 0, "licencesHeader"))
                .throwWhenInvalid(() -> new IllegalArgumentException("The licences file " + file + " needs the columns"
                        + " resource_id, licence and origin. Nothing was changed."));
        Map<Integer, Licence> licences = new HashMap<>();
        List<String> problems = new ArrayList<>();
        for (int n = 1; n < lines.size(); n++) {
            if (lines.get(n).isBlank()) {
                continue;
            }
            String[] cells = lines.get(n).split("\t", -1);
            String resourceId = cell(cells, id);
            Licence row = new Licence(cell(cells, licence), cell(cells, origin), blankAsNull(cell(cells, zenodo)));
            Integer parsed = positiveInt(resourceId);
            if (parsed == null || !EolLicence.of(row.licence()).isValid() || !LICENCE_ORIGINS.contains(row.origin())
                    || licences.putIfAbsent(parsed, row) != null) {
                problems.add("line " + (n + 1) + ": " + lines.get(n));
            }
        }
        methodObserver.state(s -> s
                .isTrue(problems.isEmpty(), "wellFormedLicences"))
                .throwWhenInvalid(() -> new IllegalArgumentException("The licences file " + file + " has rows without"
                        + " a resource id, with a malformed licence or an origin other than ZENODO or CURATED, or"
                        + " naming a resource twice: " + String.join("; ", problems) + ". Nothing was changed."));
        return licences;
    }

    private static String cell(String[] cells, int position) {
        return position >= 0 && position < cells.length ? cells[position].strip() : "";
    }

    private static @Nullable String blankAsNull(String value) {
        return value.isEmpty() ? null : value;
    }

    /** {@code value} as an {@code int} of at least 1, or null. */
    static @Nullable Integer positiveInt(@Nullable String value) {
        if (value == null || value.isEmpty() || value.length() > 10 || !value.chars().allMatch(c -> c >= '0' && c <= '9')) {
            return null;
        }
        long parsed = Long.parseLong(value);
        return parsed >= 1 && parsed <= Integer.MAX_VALUE ? (int) parsed : null;
    }
}
