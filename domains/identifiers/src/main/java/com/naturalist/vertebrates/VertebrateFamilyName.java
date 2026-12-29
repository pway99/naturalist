package com.naturalist.vertebrates;

import com.naturalist.ddd.EntityName;
import com.naturalist.taxonomy.LinealRank;

/**
 * Strongly typed natural key for {@code VertebrateFamily} entities — the family-rank permit of
 * {@link VertebrateRankName}. The slug is the lowercase kebab form of the Linnaean family name,
 * e.g. {@code "corvidae"}, {@code "viperidae"}. Cross-domain references carry {@code VertebrateFamilyName} rather than
 * importing {@code vertebrates-api}, preserving DAG integrity.
 */
public final class VertebrateFamilyName extends EntityName implements VertebrateRankName {

    private VertebrateFamilyName(String value) {
        super(value);
    }

    public static VertebrateFamilyName of(String value) {
        return new VertebrateFamilyName(value);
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
