package com.naturalist.authority.eol;

import com.naturalist.authority.OnlineSource;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * The source text for one page's rank description and the citations of every fact line value in it, in text order.
 * {@code citations} is copied unmodifiable on construction, and null becomes empty, counted at WARN.
 */
public record EolRankFacts(EolPageId page, String text, List<OnlineSource> citations) implements ValueObject {

    private static final Observer observer = Observer.forClass(EolRankFacts.class);

    public EolRankFacts {
        List<OnlineSource> given = citations;
        citations = observer.arguments("constructor", i -> i
                .notNull(given, "citations"))
                .observe(Level.WARN)
                .whenValid(() -> Collections.unmodifiableList(new ArrayList<>(given)))
                .otherwise(List::of);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedValue(page, "page")
                .notBlank(text, "text")
                .observableCollection(citations, "citations");
    }
}
