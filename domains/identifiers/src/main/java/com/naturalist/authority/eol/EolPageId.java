package com.naturalist.authority.eol;

import com.naturalist.ddd.NamedValue;
import org.apache.commons.lang3.StringUtils;

/**
 * EOL's native record identifier — a page id, shaped to EOL's API: a positive whole number of at most 18 digits, so it always fits a {@code long} (real ids have 8 or 9).
 * A {@link NamedValue}, not a {@code ValueObject}, and not a kernel id
 * type. Shared by the EOL family (deep-links, the trait fetch) and the organism domains, which store
 * the page of each rank they catalogue; it lives in {@code identifiers} so the organism apis never depend on {@code eol-api}.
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