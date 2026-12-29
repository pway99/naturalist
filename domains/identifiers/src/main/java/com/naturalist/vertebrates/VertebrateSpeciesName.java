package com.naturalist.vertebrates;

import com.naturalist.ddd.EntityName;
import com.naturalist.taxonomy.LinealRank;

/**
 * Strongly typed natural key for {@code VertebrateSpecies} entities — the species-rank permit of
 * {@link VertebrateRankName}. The slug is the lowercase kebab form of the Linnaean species name,
 * e.g. {@code "crotalus-oreganus"}. Cross-domain references carry {@code VertebrateSpeciesName} rather than
 * importing {@code vertebrates-api}, preserving DAG integrity.
 */
public final class VertebrateSpeciesName extends EntityName implements VertebrateRankName {

    private VertebrateSpeciesName(String value) {
        super(value);
    }

    public static VertebrateSpeciesName of(String value) {
        return new VertebrateSpeciesName(value);
    }

    @Override
    protected int maxLength() {
        return 64;
    }

    @Override
    public LinealRank rank() {
        return LinealRank.SPECIES;
    }
}
