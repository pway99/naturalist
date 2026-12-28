package com.naturalist.taxonomy;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Observer;

import java.util.Locale;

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

    private static final Observer observer = Observer.forClass(TaxonomicSlugs.class);

    private TaxonomicSlugs() {
    }

    static String familySlug(TaxonomicFamily family) {
        observer.arguments("familySlug", i -> i.namedValue(family, "family")).throwWhenInvalid();
        return kebab(NamedValues.value(family));
    }

    static String genusSlug(TaxonomicGenus genus) {
        observer.arguments("genusSlug", i -> i.namedValue(genus, "genus")).throwWhenInvalid();
        return kebab(NamedValues.value(genus));
    }

    static String orderSlug(TaxonomicOrder order) {
        observer.arguments("orderSlug", i -> i.namedValue(order, "order")).throwWhenInvalid();
        return kebab(NamedValues.value(order));
    }

    static String binomial(TaxonomicGenus genus, TaxonomicSpecies species) {
        observer.arguments("binomial", i -> i
                .namedValue(genus, "genus")
                .namedValue(species, "species"))
                .throwWhenInvalid();
        return kebab(NamedValues.value(genus)) + "-" + kebab(NamedValues.value(species));
    }

    static String trinomial(TaxonomicGenus genus, TaxonomicSpecies species, TaxonomicSubspecies subspecies) {
        observer.arguments("trinomial", i -> i
                .namedValue(genus, "genus")
                .namedValue(species, "species")
                .namedValue(subspecies, "subspecies"))
                .throwWhenInvalid();
        return binomial(genus, species) + "-" + kebab(NamedValues.value(subspecies));
    }

    private static String kebab(String value) {
        return value.toLowerCase(Locale.ROOT).replaceAll("[\\s_]+", "-");
    }
}
