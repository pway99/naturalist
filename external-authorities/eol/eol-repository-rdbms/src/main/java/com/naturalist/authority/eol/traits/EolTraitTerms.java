package com.naturalist.authority.eol.traits;

import com.naturalist.observability.Observer;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Resolves the term URIs a write refers to into {@code term.id}s, in one read per write. The repository write path
 * never adds a term (the importer adds unknown ones); a URI the table does not hold is answered as missing, for the
 * adapter to refuse as a foreign-key violation.
 */
final class EolTraitTerms {

    private static final Observer observer = Observer.forClass(EolTraitTerms.class);

    private EolTraitTerms() {
    }

    /** URI to id for every URI of {@code uris} the table holds, read through {@code select}. */
    static Map<String, Integer> resolve(List<String> uris, Function<Set<String>, List<EolTermRef>> select) {
        observer.arguments("resolve", i -> i
                .notNull(uris, "uris")
                .notNull(select, "select"))
                .throwWhenInvalid();
        Map<String, Integer> ids = new HashMap<>();
        if (uris.isEmpty()) return ids;
        select.apply(new LinkedHashSet<>(uris)).forEach(ref -> ids.put(ref.uri, ref.id));
        return ids;
    }

    /** The URIs of {@code uris} that {@code ids} lacks, in order, without repeats. */
    static List<String> missing(List<String> uris, Map<String, Integer> ids) {
        observer.arguments("missing", i -> i
                .notNull(uris, "uris")
                .notNull(ids, "ids"))
                .throwWhenInvalid();
        return uris.stream().filter(uri -> !ids.containsKey(uri)).distinct().toList();
    }
}
