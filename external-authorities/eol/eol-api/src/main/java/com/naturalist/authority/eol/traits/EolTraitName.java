package com.naturalist.authority.eol.traits;

import com.naturalist.ddd.EntityName;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Natural key of an EOL trait record: EOL's {@code eol_pk} lowercased, either {@code r573-pk211621440} (from
 * {@code R573-PK211621440}) or 32 hexadecimal characters.
 */
public final class EolTraitName extends EntityName {

    private static final Pattern TRAIT_PK = Pattern.compile("^R[0-9]+-PK[0-9]+$|^[0-9a-f]{32}$");
    private static final Observer observer = Observer.forClass(EolTraitName.class);

    private EolTraitName(String value) {
        super(value);
    }

    public static EolTraitName of(String slug) {
        return new EolTraitName(slug);
    }

    /** The name for an {@code eol_pk} such as {@code R573-PK211621440} or 32 lowercase hex; refuses anything else. */
    public static EolTraitName fromTraitPk(@Nullable String traitPk) {
        observer.arguments("fromTraitPk", i -> i
                .isTrue(traitPk != null && TRAIT_PK.matcher(traitPk).matches(), "traitPk"))
                .throwWhenInvalid();
        return new EolTraitName(traitPk.toLowerCase(Locale.ROOT));
    }

    /** EOL's {@code eol_pk}, as its record links spell it: {@code R573-PK211621440}; a hex pk unchanged. */
    public String traitPk() {
        observer.state("traitPk", s -> s
                .notNull(value(), "value"))
                .throwWhenInvalid();
        return value().startsWith("r") ? value().toUpperCase(Locale.ROOT) : value();
    }

    @Override
    protected int maxLength() {
        return 32;
    }
}
