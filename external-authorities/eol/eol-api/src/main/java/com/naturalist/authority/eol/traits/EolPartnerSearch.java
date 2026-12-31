package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.Criteria;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Finds the organisms recorded with a page: those its records name, and those whose records name it. A search with
 * no {@code predicates} finds none; one with no {@code sources} counts none apart.
 *
 * @param page       the organism whose partners are looked for
 * @param predicates the kinds of record to read
 * @param sources    the first words of the source texts to count apart, compared letter for letter
 */
public record EolPartnerSearch(EolPageId page, Set<EolTermUri> predicates, Set<String> sources)
        implements Criteria {

    private static final Observer observer = Observer.forClass(EolPartnerSearch.class);

    /** A missing set is held as an empty one, and counted at WARN. */
    public EolPartnerSearch {
        MethodObserver methodObserver = observer.forMethod("constructor");
        predicates = copyOf(methodObserver, predicates, "predicates");
        sources = copyOf(methodObserver, sources, "sources");
    }

    private static <T> Set<T> copyOf(MethodObserver methodObserver, @Nullable Set<T> set, String name) {
        return methodObserver.arguments(i -> i
                .notNull(set, name))
                .observe(Level.WARN)
                .whenValid(() -> Collections.unmodifiableSet(new LinkedHashSet<>(set)))
                .otherwise(Set::of);
    }

    /** True when no source is blank: every text starts with an empty one. */
    boolean sourcesHaveWords() {
        return sources.stream().noneMatch(StringUtils::isBlank);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedValue(page, "page")
                .namedValueCollection(predicates, "predicates")
                .isTrue(sourcesHaveWords(), "sourcesHaveWords");
    }
}
