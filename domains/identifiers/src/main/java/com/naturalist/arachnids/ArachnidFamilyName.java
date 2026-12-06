package com.naturalist.arachnids;

import com.naturalist.ddd.EntityName;
import com.naturalist.taxonomy.LinealRank;

/**
 * Strongly typed natural key for {@code ArachnidFamily} entities — the family-rank permit of
 * {@link ArachnidRankName}. The slug is the lowercase kebab form of the Linnaean family name,
 * e.g. {@code "thomisidae"}, {@code "salticidae"}. Cross-domain references carry {@code ArachnidFamilyName} rather than
 * importing {@code arachnids-api}, preserving DAG integrity.
 */
public final class ArachnidFamilyName extends EntityName implements ArachnidRankName {

    private ArachnidFamilyName(String value) {
        super(value);
    }

    public static ArachnidFamilyName of(String value) {
        return new ArachnidFamilyName(value);
    }

    @Override
    protected int maxLength() {
        return 64;
    }

    @Override
    public LinealRank rank() {
        return LinealRank.FAMILY;
    }
}
