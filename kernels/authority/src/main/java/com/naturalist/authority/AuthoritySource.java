package com.naturalist.authority;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * The external authority a reference came from — e.g. EOL, iNaturalist.
 * Open provider metadata: the kernel names no concrete source; each
 * provider defines its own {@code AuthoritySource} constant in its api.
 */
public record AuthoritySource(String id, String displayName) implements ValueObject {

    /** The longest source id the store holds (the {@code citation.authority_source_id} column). */
    public static final Integer MAX_ID_LENGTH = 64;

    /** The longest display name the store holds (the {@code citation.authority_source_display_name} column). */
    public static final Integer MAX_DISPLAY_NAME_LENGTH = 128;

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(id, "id")
                .maxLength(id, MAX_ID_LENGTH, "id")
                .notBlank(displayName, "displayName")
                .maxLength(displayName, MAX_DISPLAY_NAME_LENGTH, "displayName");
    }
}