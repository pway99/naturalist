package com.naturalist.authority.eol.console;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.authority.eol.traits.EolTerm;
import com.naturalist.authority.eol.traits.EolTermUri;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The words a page of facts needs beside the facts: each term's label and each linked page's canonical name, read
 * once for the whole page. A term or page this holds no entry for reads as its URI or its page id.
 */
public record EolNames(Map<EolTermUri, EolTerm> terms, Map<EolPageId, EolTaxon> pages) implements ValueObject {

    private static final Observer observer = Observer.forClass(EolNames.class);

    /** A missing map is held as an empty one, and counted at WARN. */
    public EolNames {
        MethodObserver methodObserver = observer.forMethod("constructor");
        Map<EolTermUri, EolTerm> givenTerms = terms;
        terms = methodObserver.arguments(i -> i
                .notNull(givenTerms, "terms"))
                .observe(Level.WARN)
                .whenValid(() -> Collections.unmodifiableMap(new LinkedHashMap<>(givenTerms)))
                .otherwise(Map::of);
        Map<EolPageId, EolTaxon> givenPages = pages;
        pages = methodObserver.arguments(i -> i
                .notNull(givenPages, "pages"))
                .observe(Level.WARN)
                .whenValid(() -> Collections.unmodifiableMap(new LinkedHashMap<>(givenPages)))
                .otherwise(Map::of);
    }

    public static EolNames of(Map<EolTermUri, EolTerm> terms, Map<EolPageId, EolTaxon> pages) {
        return new EolNames(terms, pages);
    }

    public static EolNames empty() {
        return new EolNames(Map.of(), Map.of());
    }

    /** The term's label, else its URI; an empty string for no term, and for a malformed one, which is counted at WARN. */
    public String label(@Nullable EolTermUri uri) {
        if (observer.arguments("label", i -> i
                .namedValueOrNull(uri, "uri"))
                .observe(Level.WARN)
                .isNotValid() || uri == null) {
            return "";
        }
        EolTerm term = terms.get(uri);
        return term == null || term.label() == null || term.label().isBlank()
                ? String.valueOf(NamedValues.value(uri))
                : term.label();
    }

    /** The page's canonical name, else "page" and its id; an empty string for no page. */
    public String pageName(@Nullable EolPageId page) {
        if (observer.arguments("pageName", i -> i
                .namedValue(page, "page"))
                .observe(Level.WARN)
                .isNotValid()) {
            return "";
        }
        EolTaxon taxon = pages.get(page);
        return taxon == null ? "page " + NamedValues.value(page) : taxon.canonicalName();
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entries(terms, "terms",
                        (c, uri) -> c.namedValue(uri, "uri"),
                        (c, term) -> c.namedEntity(term, "term"))
                .entries(pages, "pages",
                        (c, page) -> c.namedValue(page, "page"),
                        (c, taxon) -> c.namedEntity(taxon, "taxon"));
    }
}
