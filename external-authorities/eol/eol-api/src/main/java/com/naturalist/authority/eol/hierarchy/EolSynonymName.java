package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.EntityName;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Natural key of an EOL hierarchy synonym: the lowercase kebab form of EOL's own identifier,
 * e.g. {@code syn-000000000001}. The identifier is {@code SYN-} followed by twelve digits.
 */
public final class EolSynonymName extends EntityName {

    private static final Pattern TAXON_ID = Pattern.compile("^SYN-[0-9]{12}$");
    private static final Observer observer = Observer.forClass(EolSynonymName.class);

    private EolSynonymName(String value) {
        super(value);
    }

    public static EolSynonymName of(String slug) {
        return new EolSynonymName(slug);
    }

    /** The name for an EOL identifier such as {@code SYN-000000000001}; refuses anything else. */
    public static EolSynonymName fromTaxonId(@Nullable String taxonId) {
        observer.arguments("fromTaxonId", i -> i
                .isTrue(taxonId != null && TAXON_ID.matcher(taxonId).matches(), "taxonId"))
                .throwWhenInvalid();
        return new EolSynonymName(taxonId.toLowerCase(Locale.ROOT));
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
