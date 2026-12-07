package com.naturalist.arachnids;

import com.naturalist.ddd.EntityName;
import com.naturalist.taxonomy.LinealRank;

/**
 * Strongly typed natural key for {@code ArachnidOrder} entities — the order-rank permit of
 * {@link ArachnidRankName}. The slug is the lowercase kebab form of the Linnaean order name,
 * e.g. {@code "araneae"}, {@code "opiliones"}. Cross-domain references carry {@code ArachnidOrderName} rather than
 * importing {@code arachnids-api}, preserving DAG integrity.
 */
public final class ArachnidOrderName extends EntityName implements ArachnidRankName {

    private ArachnidOrderName(String value) {
        super(value);
    }

    public static ArachnidOrderName of(String value) {
        return new ArachnidOrderName(value);
    }

    @Override
    protected int maxLength() {
        return 64;
    }

    @Override
    public LinealRank rank() {
        return LinealRank.ORDER;
    }
}
