package com.naturalist.authority.eol.traits;

import com.naturalist.ddd.NamedValue;
import org.apache.commons.lang3.StringUtils;

/**
 * A term's URI, EOL's own identifier for it: predicates, values, units, and people (usually an ORCID). Records
 * refer to terms by URI, as they refer to taxa by page id.
 */
public record EolTermUri(String value) implements NamedValue<String> {

    public static final int MAX_LENGTH = 512;

    public static EolTermUri of(String value) {
        return new EolTermUri(value);
    }

    @Override
    public boolean isValid() {
        return StringUtils.isNotBlank(value)
                && value.length() <= MAX_LENGTH
                && (value.startsWith("http://") || value.startsWith("https://"));
    }
}
