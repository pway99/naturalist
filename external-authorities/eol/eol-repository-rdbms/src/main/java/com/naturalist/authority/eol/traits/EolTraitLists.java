package com.naturalist.authority.eol.traits;

import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.List;

/**
 * The one list encoding the trait mappers read: a select aggregates a link table into a single text column with
 * {@code string_agg(..., chr(31))}, the ASCII unit separator, which no URI or slug holds, so a row maps with no type
 * handler and its Dbo needs no further read.
 */
final class EolTraitLists {

    /** The separator the mappers aggregate with, as SQL. */
    static final String SEPARATOR_SQL = "chr(31)";

    private static final String SEPARATOR = String.valueOf((char) 31);

    private EolTraitLists() {
    }

    /** The values of an aggregated column, in its order; empty for null (no linked rows). */
    static List<String> split(@Nullable String aggregated) {
        return aggregated == null ? List.of() : Arrays.asList(aggregated.split(SEPARATOR, -1));
    }
}
