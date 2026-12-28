package com.naturalist.authority;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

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
 * cites nothing. Null becomes empty, counted at WARN, and the list is copied unmodifiable.
 */
public record AuthorityContent(
        AuthorityReference reference,
        String content,
        List<OnlineSource> citations
) implements ValueObject {

    private static final Observer observer = Observer.forClass(AuthorityContent.class);

    public AuthorityContent {
        List<OnlineSource> given = citations;
        citations = observer.arguments("constructor", i -> i
                .notNull(given, "citations"))
                .observe(Level.WARN)
                .whenValid(() -> Collections.unmodifiableList(new ArrayList<>(given)))
                .otherwise(List::of);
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
                .observableCollection(citations, "citations");
    }
}
