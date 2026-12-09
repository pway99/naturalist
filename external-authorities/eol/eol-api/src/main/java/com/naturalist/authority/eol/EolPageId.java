package com.naturalist.authority.eol;

import com.naturalist.ddd.NamedValue;
import org.apache.commons.lang3.StringUtils;

/**
 * EOL's native record identifier — a page id, shaped to EOL's API: a positive whole number of at most 18 digits, so it always fits a {@code long} (real ids have 8 or 9).
 * A {@link NamedValue}, not a {@code ValueObject}, and not a kernel id
 * type: it never crosses the authority port. Used inside the EOL family
 * to build deep-links (and to key the trait fetch in Phase 4).
 */
public record EolPageId(String value) implements NamedValue<String> {

    public static EolPageId of(String value) {
        return new EolPageId(value);
    }

    @Override
    public boolean isValid() {
        return StringUtils.isNotBlank(value) && value.matches("[1-9][0-9]{0,17}");
    }
}