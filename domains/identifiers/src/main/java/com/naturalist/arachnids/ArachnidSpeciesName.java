package com.naturalist.arachnids;

import com.naturalist.ddd.EntityName;
import com.naturalist.taxonomy.LinealRank;

/**
 * Strongly typed natural key for {@code ArachnidSpecies} entities — the species-rank permit of
 * {@link ArachnidRankName}. The slug is the lowercase kebab form of the Linnaean species name,
 * e.g. {@code "latrodectus-mactans"}. Cross-domain references carry {@code ArachnidSpeciesName} rather than
 * importing {@code arachnids-api}, preserving DAG integrity.
 */
public final class ArachnidSpeciesName extends EntityName implements ArachnidRankName {

    private ArachnidSpeciesName(String value) {
        super(value);
    }

    public static ArachnidSpeciesName of(String value) {
        return new ArachnidSpeciesName(value);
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
