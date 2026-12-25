package com.naturalist.authority.eol;

import com.naturalist.authority.OnlineSource;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * The source text for one page's rank description and the citations of every fact line value in it, in text order.
 * {@code citations} is copied unmodifiable on construction, and null becomes empty.
 */
public record EolRankFacts(EolPageId page, String text, List<OnlineSource> citations) implements ValueObject {

    public EolRankFacts {
        citations = citations == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(citations));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedValue(page, "page")
                .notBlank(text, "text")
                .observableCollection(citations, "citations");
    }
}
