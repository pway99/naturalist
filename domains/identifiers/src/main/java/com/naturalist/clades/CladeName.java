package com.naturalist.clades;

import com.naturalist.ddd.EntityName;

/**
 * A clade's slug as a typed name (e.g. {@code "holometabola"}, {@code "drosophila-sensu-stricto"}): the key a
 * clade is stored and linked by, and what a URL path names it by. It holds what it was given, valid or not;
 * {@link #isValid()} says whether it is a kebab-case slug. It lives in identifiers because several domains name a
 * clade ({@code placedIn}) without depending on the clades domain.
 */
public final class CladeName extends EntityName {

    private CladeName(String value) {
        super(value);
    }

    public static CladeName of(String value) {
        return new CladeName(value);
    }

    @Override
    protected int maxLength() {
        return 64;
    }
}
