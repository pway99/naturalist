package com.naturalist.eol.importer;

import org.jspecify.annotations.Nullable;

/**
 * Repairs the two parsing bugs in the Dynamic Hierarchy's {@code canonicalName}, and nothing else: EOL's own canonical
 * forms (rank markers and subgenera dropped, diacritics folded, quotes removed) are kept as they are.
 *
 * <ol>
 *   <li>{@link Rule#HYBRID_SIGN}: the scientific name starts with {@code × } and the canonical name does not, so the
 *   canonical name gets the sign back ({@code Pleuriditrichum} becomes {@code × Pleuriditrichum}).</li>
 *   <li>{@link Rule#PARENTHESISED_AUTHOR}: the authorship starts with {@code (} + canonical name + {@code )}, so the
 *   canonical name is the basionym's author: it becomes the scientific name without the trailing {@code " " +
 *   authorship} ({@code Payer} becomes {@code Cystopteridaceae}). When the scientific name does not end that way, it is
 *   kept.</li>
 * </ol>
 */
public final class CanonicalNameRepair {

    private static final String HYBRID = "× ";

    private CanonicalNameRepair() {
    }

    /** Which repair fired. */
    public enum Rule {
        HYBRID_SIGN,
        PARENTHESISED_AUTHOR
    }

    /** The canonical name to store, and the rule that changed it, or null when it is kept as EOL wrote it. */
    public record Repaired(String canonicalName, @Nullable Rule rule) {
    }

    public static Repaired repair(String scientificName, String canonicalName, @Nullable String authorship) {
        String scientific = scientificName == null ? "" : scientificName;
        String canonical = canonicalName == null ? "" : canonicalName;
        if (scientific.startsWith(HYBRID) && !canonical.startsWith(HYBRID)) {
            return new Repaired(HYBRID + canonical, Rule.HYBRID_SIGN);
        }
        if (authorship != null && !authorship.isEmpty() && authorship.startsWith("(" + canonical + ")")
                && scientific.endsWith(" " + authorship)) {
            return new Repaired(scientific.substring(0, scientific.length() - authorship.length() - 1),
                    Rule.PARENTHESISED_AUTHOR);
        }
        return new Repaired(canonical, null);
    }
}
