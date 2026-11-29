package com.naturalist.taxonomy;

import com.naturalist.ddd.NamedValues;

import java.util.Locale;
import java.util.Objects;

/**
 * Slug-derivation helpers for living-organism Linnaean taxa.
 * <p>
 * The binomial and trinomial slugs are mechanical functions of the rank
 * epithets — there is no per-entry slug-design judgment. An entity cannot
 * disagree with itself, because the slug is derivable from its taxonomic
 * data.
 *
 * <p>Whitespace and underscores in epithets collapse to single hyphens; the
 * result is lower-cased. Inputs are expected to satisfy their own
 * {@code NamedValue.isValid()} contract before they reach this helper.
 */
final class TaxonomicSlugs {

    private TaxonomicSlugs() {
    }

    static String familySlug(TaxonomicFamily family) {
        Objects.requireNonNull(family, "family");
        return kebab(NamedValues.value(family));
    }

    static String genusSlug(TaxonomicGenus genus) {
        Objects.requireNonNull(genus, "genus");
        return kebab(NamedValues.value(genus));
    }

    static String orderSlug(TaxonomicOrder order) {
        Objects.requireNonNull(order, "order");
        return kebab(NamedValues.value(order));
    }

    static String binomial(TaxonomicGenus genus, TaxonomicSpecies species) {
        Objects.requireNonNull(genus, "genus");
        Objects.requireNonNull(species, "species");
        return kebab(NamedValues.value(genus)) + "-" + kebab(NamedValues.value(species));
    }

    static String trinomial(TaxonomicGenus genus, TaxonomicSpecies species, TaxonomicSubspecies subspecies) {
        Objects.requireNonNull(subspecies, "subspecies");
        return binomial(genus, species) + "-" + kebab(NamedValues.value(subspecies));
    }

    private static String kebab(String value) {
        return value.toLowerCase(Locale.ROOT).replaceAll("[\\s_]+", "-");
    }
}
