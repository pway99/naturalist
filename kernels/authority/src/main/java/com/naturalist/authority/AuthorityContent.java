package com.naturalist.authority;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * Textual content retrieved from an external authority's page for a given
 * reference. Used as grounded source material for Durrell description
 * generation — the {@code TextGenerationService}
 * reshapes this content into four levels rather than generating from
 * training data.
 *
 * <p>{@code citations} are the sources of the facts {@code content} states, in text order; none when the authority
 * cites nothing. Null becomes empty and the list is copied unmodifiable.
 */
public record AuthorityContent(
        AuthorityReference reference,
        String content,
        List<OnlineSource> citations
) implements ValueObject {

    public AuthorityContent {
        citations = citations == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(citations));
    }

    /** Content that cites nothing. */
    public AuthorityContent(AuthorityReference reference, String content) {
        this(reference, content, List.of());
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(reference, "reference")
                .notBlank(content, "content")
                .notNull(citations, "citations")
                .noNullElements(citations, "citations");
    }
}
