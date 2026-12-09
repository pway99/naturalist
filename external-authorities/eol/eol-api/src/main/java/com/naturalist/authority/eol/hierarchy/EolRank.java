package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.NamedValue;
import org.apache.commons.lang3.StringUtils;

/** A taxonomic rank as the hierarchy file spells it, e.g. {@code species}, {@code subfamily}. */
public record EolRank(String value) implements NamedValue<String> {

    public static final int MAX_LENGTH = 32;

    public static EolRank of(String value) {
        return new EolRank(value);
    }

    @Override
    public boolean isValid() {
        return StringUtils.isNotBlank(value) && value.length() <= MAX_LENGTH;
    }
}
