package com.naturalist.authority.eol.console;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.authority.eol.traits.EolPageTraits;
import com.naturalist.authority.eol.traits.EolTerm;
import com.naturalist.authority.eol.traits.EolTermUri;
import com.naturalist.authority.eol.traits.EolTraitQuery;
import com.naturalist.authority.eol.traits.EolTraitValue;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.naturalist.observability.Rules.only;

/**
 * Reads the names a page of facts shows beside the facts, one read each however many facts the page holds: the
 * labels of the terms its records use, and the canonical names of the pages they link (the page a fact is inherited
 * from, and a value that is another page).
 */
final class EolTaxonPages {

    private static final Observer observer = Observer.forClass(EolTaxonPages.class);

    private final EolHierarchyQuery hierarchy;
    private final EolTraitQuery traits;

    EolTaxonPages(EolHierarchyQuery hierarchy, EolTraitQuery traits) {
        this.hierarchy = hierarchy;
        this.traits = traits;
    }

    /** The terms the entries use beside their predicate; one read back invalid is counted at WARN and left out. */
    Map<EolTermUri, EolTerm> terms(Collection<EolPageTraits.Entry> entries) {
        MethodObserver methodObserver = observer.forMethod("terms");
        methodObserver.arguments(i -> i.notNull(entries, "entries")).throwWhenInvalid();
        for (EolPageTraits.Entry entry : entries) {
            methodObserver.arguments(i -> i
                    .valueObject(entry, "entry", only(EolPageTraits.Entry::trait)))
                    .throwWhenInvalid();
        }
        Set<EolTermUri> uris = entries.stream()
                .flatMap(entry -> entry.trait().termsUsed().stream())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return uris.isEmpty() ? Map.of() : traits.terms().byUris(uris).stream()
                .filter(methodObserver.validState(Level.WARN, (i, term) -> i
                        .namedEntity(term, "term")))
                .collect(Collectors.toMap(EolTerm::uri, term -> term, (first, second) -> first));
    }

    /** The pages the entries link; one read back invalid, or without a page id, is counted at WARN and left out. */
    Map<EolPageId, EolTaxon> pages(Collection<EolPageTraits.Entry> entries) {
        MethodObserver methodObserver = observer.forMethod("pages");
        methodObserver.arguments(i -> i.notNull(entries, "entries")).throwWhenInvalid();
        for (EolPageTraits.Entry entry : entries) {
            methodObserver.arguments(i -> i
                    .valueObject(entry, "entry", only(EolPageTraits.Entry::trait, EolPageTraits.Entry::inheritedFrom)))
                    .throwWhenInvalid();
        }
        Set<EolPageId> pages = new LinkedHashSet<>();
        for (EolPageTraits.Entry entry : entries) {
            if (entry.inheritedFrom() != null) {
                pages.add(entry.inheritedFrom());
            }
            if (entry.trait().value() instanceof EolTraitValue.PageValue linked && linked.page() != null) {
                pages.add(linked.page());
            }
        }
        return pages.isEmpty() ? Map.of() : hierarchy.taxa().byPageIds(pages).stream()
                .filter(methodObserver.validState(Level.WARN, (i, taxon) -> i
                        .namedEntity(taxon, "linkedPage")
                        .notNull(taxon, EolTaxon::pageId, "linkedPageId")))
                .collect(Collectors.toMap(EolTaxon::pageId, taxon -> taxon, (first, second) -> first));
    }
}
