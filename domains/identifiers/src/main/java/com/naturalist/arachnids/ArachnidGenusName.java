package com.naturalist.arachnids;

import com.naturalist.ddd.EntityName;
import com.naturalist.taxonomy.LinealRank;

/**
 * Strongly typed natural key for {@code ArachnidGenus} entities — the genus-rank permit of
 * {@link ArachnidRankName}. The slug is the lowercase kebab form of the Linnaean genus name,
 * e.g. {@code "latrodectus"}, {@code "misumena"}. Cross-domain references carry {@code ArachnidGenusName} rather than
 * importing {@code arachnids-api}, preserving DAG integrity.
 */
public final class ArachnidGenusName extends EntityName implements ArachnidRankName {

    private ArachnidGenusName(String value) {
        super(value);
    }

    public static ArachnidGenusName of(String value) {
        return new ArachnidGenusName(value);
    }

    @Override
    protected int maxLength() {
        return 64;
    }

    @Override
    public LinealRank rank() {
        return LinealRank.GENUS;
    }
}
