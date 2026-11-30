package com.naturalist.insects;

import com.naturalist.ddd.EntityName;
import com.naturalist.taxonomy.LinealRank;

public final class InsectSpeciesName extends EntityName implements InsectRankName {

    /** The longest value this name holds. */
    public static final Integer MAX_LENGTH = 64;

    private InsectSpeciesName(String value) {
        super(value);
    }

    public static InsectSpeciesName of(String value) {
        return new InsectSpeciesName(value);
    }

    @Override
    protected int maxLength() {
        return MAX_LENGTH;
    }

    @Override
    public LinealRank rank() {
        return LinealRank.SPECIES;
    }
}
