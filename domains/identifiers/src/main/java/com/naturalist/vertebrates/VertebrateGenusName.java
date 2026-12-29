package com.naturalist.vertebrates;

import com.naturalist.ddd.EntityName;
import com.naturalist.taxonomy.LinealRank;

/**
 * Strongly typed natural key for {@code VertebrateGenus} entities — the genus-rank permit of
 * {@link VertebrateRankName}. The slug is the lowercase kebab form of the Linnaean genus name,
 * e.g. {@code "aphelocoma"}, {@code "crotalus"}. Cross-domain references carry {@code VertebrateGenusName} rather than
 * importing {@code vertebrates-api}, preserving DAG integrity.
 */
public final class VertebrateGenusName extends EntityName implements VertebrateRankName {

    private VertebrateGenusName(String value) {
        super(value);
    }

    public static VertebrateGenusName of(String value) {
        return new VertebrateGenusName(value);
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
