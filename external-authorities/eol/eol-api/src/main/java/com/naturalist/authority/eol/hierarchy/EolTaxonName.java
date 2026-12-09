package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.EntityName;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Natural key of an EOL hierarchy taxon: the lowercase kebab form of EOL's own identifier,
 * e.g. {@code eol-000001071526}. The identifier is {@code EOL-} followed by twelve digits.
 */
public final class EolTaxonName extends EntityName {

    private static final Pattern TAXON_ID = Pattern.compile("^EOL-[0-9]{12}$");
    private static final Observer observer = Observer.forClass(EolTaxonName.class);

    private EolTaxonName(String value) {
        super(value);
    }

    public static EolTaxonName of(String slug) {
        return new EolTaxonName(slug);
    }

    /** The name for an EOL identifier such as {@code EOL-000001071526}; refuses anything else. */
    public static EolTaxonName fromTaxonId(@Nullable String taxonId) {
        observer.arguments("fromTaxonId", i -> i
                .isTrue(taxonId != null && TAXON_ID.matcher(taxonId).matches(), "taxonId"))
                .throwWhenInvalid();
        return new EolTaxonName(taxonId.toLowerCase(Locale.ROOT));
    }

    /** EOL's identifier, as the hierarchy file spells it. */
    public String taxonId() {
        return value().toUpperCase(Locale.ROOT);
    }

    @Override
    protected int maxLength() {
        return 16;
    }
}
