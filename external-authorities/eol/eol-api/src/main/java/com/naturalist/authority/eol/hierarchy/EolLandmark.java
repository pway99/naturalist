package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.NamedValue;

/**
 * How prominent a taxon is in EOL's hierarchy, a landmark level from 1 to 3. 3 marks the most
 * prominent taxa (the root, Life, is 3), 2 a major group, and 1 a minor landmark.
 */
public record EolLandmark(Integer value) implements NamedValue<Integer> {

    /**
     * The landmark for {@code value}. A null must be written {@code EolLandmark.of((Integer) null)}: a bare
     * {@code of(null)} is ambiguous with {@link #of(String)}.
     */
    public static EolLandmark of(Integer value) {
        return new EolLandmark(value);
    }

    /**
     * Exists for the {@code NamedValueHasFactory} gate, which wants {@code of(String)}: parses decimal text, as
     * NamedValues reads it from a file or a path; text that is not a whole number gives an invalid landmark. A null
     * landmark must be written {@code EolLandmark.of((Integer) null)}, not {@code of(null)}.
     */
    public static EolLandmark of(String text) {
        return new EolLandmark(text != null && text.strip().matches("[0-9]{1,9}") ? Integer.valueOf(text.strip()) : null);
    }

    @Override
    public boolean isValid() {
        return value != null && value >= 1 && value <= 3;
    }
}
