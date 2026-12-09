package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.NamedValue;
import org.apache.commons.lang3.StringUtils;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A scientific name offered for matching. {@link #matchKey()} is the one normalisation both the
 * importer and the lookups use, so a name typed with a rank marker, a diacritic or a hybrid sign
 * still meets the stored name.
 */
public record EolSearchName(String value) implements NamedValue<String> {

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern QUOTES = Pattern.compile("['\"‘’]");
    private static final Pattern HYBRID_SIGN = Pattern.compile("×");
    private static final Pattern HYBRID_X = Pattern.compile("(?<![\\p{L}\\p{N}])x(?=\\s+\\p{L})");
    private static final Pattern PARENTHETICAL = Pattern.compile("\\([^)]*\\)");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Set<String> RANK_MARKERS = Set.of(
            "var.", "subvar.", "subsp.", "ssp.", "f.", "forma", "subf.", "sect.", "subsect.", "ser.", "subgen.");

    public static EolSearchName of(String value) {
        return new EolSearchName(value);
    }

    @Override
    public boolean isValid() {
        return StringUtils.isNotBlank(value);
    }

    /** The comparison form of the name: lowercase, unaccented, without rank markers, hybrid signs or parentheticals. */
    public String matchKey() {
        if (value == null) {
            return "";
        }
        String text = MARKS.matcher(Normalizer.normalize(value, Normalizer.Form.NFD)).replaceAll("")
                .toLowerCase(Locale.ROOT);
        text = QUOTES.matcher(text).replaceAll("");
        text = HYBRID_SIGN.matcher(text).replaceAll(" ");
        text = HYBRID_X.matcher(text).replaceAll(" ");
        text = PARENTHETICAL.matcher(text).replaceAll(" ");
        StringBuilder key = new StringBuilder();
        for (String token : WHITESPACE.split(text.strip())) {
            if (!token.isEmpty() && !RANK_MARKERS.contains(token)) {
                if (!key.isEmpty()) {
                    key.append(' ');
                }
                key.append(token);
            }
        }
        return key.toString();
    }
}
