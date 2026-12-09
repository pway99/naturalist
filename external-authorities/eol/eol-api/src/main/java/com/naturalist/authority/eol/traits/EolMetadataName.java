package com.naturalist.authority.eol.traits;

import com.naturalist.ddd.EntityName;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Natural key of an EOL trait metadata record: its {@code eol_pk} lowercased, e.g. {@code reference-145775814},
 * {@code metatrait-…}, {@code trait-…} or {@code occurrencemetadatum-…}.
 */
public final class EolMetadataName extends EntityName {

    private static final Pattern METADATA_PK = Pattern.compile("^[A-Za-z]+-[0-9]+$");
    private static final Observer observer = Observer.forClass(EolMetadataName.class);

    private EolMetadataName(String value) {
        super(value);
    }

    public static EolMetadataName of(String slug) {
        return new EolMetadataName(slug);
    }

    /** The name for a metadata {@code eol_pk} such as {@code Reference-145775814}; refuses anything else. */
    public static EolMetadataName fromMetadataPk(@Nullable String metadataPk) {
        observer.arguments("fromMetadataPk", i -> i
                .isTrue(metadataPk != null && METADATA_PK.matcher(metadataPk).matches(), "metadataPk"))
                .throwWhenInvalid();
        return new EolMetadataName(metadataPk.toLowerCase(Locale.ROOT));
    }

    @Override
    protected int maxLength() {
        return 40;
    }
}
