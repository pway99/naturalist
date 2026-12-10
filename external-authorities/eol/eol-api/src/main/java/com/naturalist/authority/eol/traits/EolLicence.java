package com.naturalist.authority.eol.traits;

import com.naturalist.ddd.NamedValue;
import com.naturalist.ddd.WebAddress;
import org.jspecify.annotations.Nullable;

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
    /** How a page names this licence; an id this vocabulary does not know is shown as itself. */
    public String label() {
        return switch (value == null ? "" : value) {
            case "cc0-1.0" -> "CC0 1.0";
            case "cc-by-4.0" -> "CC BY 4.0";
            case "cc-by-sa-4.0" -> "CC BY-SA 4.0";
            case "cc-by-nc-4.0" -> "CC BY-NC 4.0";
            case "public-domain" -> "Public domain";
            case "unknown" -> "licence not stated by EOL";
            default -> String.valueOf(value);
        };
    }

    /** The licence deed a page links to; null for {@code unknown} and for an id this vocabulary does not know. */
    public @Nullable WebAddress deed() {
        return switch (value == null ? "" : value) {
            case "cc0-1.0" -> WebAddress.of("https://creativecommons.org/publicdomain/zero/1.0/");
            case "cc-by-4.0" -> WebAddress.of("https://creativecommons.org/licenses/by/4.0/");
            case "cc-by-sa-4.0" -> WebAddress.of("https://creativecommons.org/licenses/by-sa/4.0/");
            case "cc-by-nc-4.0" -> WebAddress.of("https://creativecommons.org/licenses/by-nc/4.0/");
            case "public-domain" -> WebAddress.of("https://creativecommons.org/publicdomain/mark/1.0/");
            default -> null;
        };
    }

    public enum Origin {
        /** The resource's own Zenodo record. */
        ZENODO,
        /** Our overrides file. */
        CURATED,
        /** Nowhere: the licence is unknown. */
        NONE
    }
}
