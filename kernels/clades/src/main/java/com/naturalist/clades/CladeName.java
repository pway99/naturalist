package com.naturalist.clades;

import com.naturalist.ddd.EntityName;

/**
 * A clade's slug as a typed name (e.g. {@code "holometabola"}, {@code "drosophila-sensu-stricto"}): what a URL
 * path names a clade by. It holds what it was given, valid or not; {@link #isValid()} says whether it is a
 * kebab-case slug, and {@link Clade#find(CladeName)} whether a clade has it. {@link Clade#slug()} stays the
 * {@code String} a clade serialises as.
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
