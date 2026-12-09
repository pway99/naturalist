package com.naturalist.eol.importer;

import com.naturalist.observability.Observer;

import java.util.regex.Pattern;

/**
 * The three Postgres schemas one import works with: {@code live}, which the app reads, {@code live_next}, which
 * {@code load} builds, and {@code live_previous}, which {@code promote} keeps until {@code drop-previous}. The names are
 * written into SQL as identifiers, so the live name must be a plain lowercase identifier, short enough that
 * {@code _previous} still fits Postgres's 63-byte limit.
 */
public record ImportSchemas(String live) {

    private static final Pattern IDENTIFIER = Pattern.compile("[a-z_][a-z0-9_]*");
    private static final int MAX_LIVE_LENGTH = 63 - "_previous".length();
    private static final Observer observer = Observer.forClass(ImportSchemas.class);

    public ImportSchemas {
        observer.arguments("constructor", i -> i
                .isTrue(live != null && IDENTIFIER.matcher(live).matches(), "liveIsAnIdentifier")
                .maxLength(live, MAX_LIVE_LENGTH, "live"))
                .throwWhenInvalid();
    }

    /** The schema {@code load} builds a release in. */
    public String next() {
        return live + "_next";
    }

    /** The schema {@code promote} moves the live release to. */
    public String previous() {
        return live + "_previous";
    }
}
