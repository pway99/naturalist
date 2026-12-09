package com.naturalist.authority.eol.traits;

import com.naturalist.ddd.NamedValue;

import java.util.regex.Pattern;

/**
 * A licence as an SPDX-style lowercase id: an open vocabulary such as {@code cc0-1.0}, {@code cc-by-4.0},
 * {@code cc-by-sa-4.0}, {@code cc-by-nc-4.0}, {@code public-domain} or {@code unknown}. Segments are joined by
 * hyphens, and a version keeps its dot.
 */
public record EolLicence(String value) implements NamedValue<String> {

    public static final int MAX_LENGTH = 32;

    public static final EolLicence CC0_1_0 = new EolLicence("cc0-1.0");
    public static final EolLicence CC_BY_4_0 = new EolLicence("cc-by-4.0");
    public static final EolLicence UNKNOWN = new EolLicence("unknown");

    private static final Pattern LICENCE_ID = Pattern.compile("^[a-z0-9]+([-.][a-z0-9]+)*$");

    public static EolLicence of(String value) {
        return new EolLicence(value);
    }

    @Override
    public boolean isValid() {
        return value != null
                && value.length() <= MAX_LENGTH
                && LICENCE_ID.matcher(value).matches();
    }

    /** Where a resource's licence came from. */
    public enum Origin {
        /** The resource's own Zenodo record. */
        ZENODO,
        /** Our overrides file. */
        CURATED,
        /** Nowhere: the licence is unknown. */
        NONE
    }
}
