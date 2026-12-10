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

import com.naturalist.authority.eol.traits.EolTrait;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Reads the names a page of facts shows beside the facts, one read each however many facts the page holds: the
 * labels of the terms its records use, and the canonical names of the pages they link (the page a fact is inherited
 * from, and a value that is another page).
 */
final class EolTaxonPages {

    private final EolHierarchyQuery hierarchy;
    private final EolTraitQuery traits;

    EolTaxonPages(EolHierarchyQuery hierarchy, EolTraitQuery traits) {
        this.hierarchy = hierarchy;
        this.traits = traits;
    }

    /** The terms the entries use beside their predicate; one read back invalid is counted at WARN and left out. */
    Map<EolTermUri, EolTerm> terms(MethodObserver methodObserver, Collection<EolPageTraits.Entry> entries) {
        methodObserver.arguments(i -> i
                .notNull(entries, "entries")
                .noNullElements(entries, "entries")
                .noNullElements(entries, EolTaxonPages::traits, "entryTraits"))
                .throwWhenInvalid();
        Set<EolTermUri> uris = entries.stream()
                .flatMap(entry -> entry.trait().termsUsed().stream())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return uris.isEmpty() ? Map.of() : traits.terms().byUris(uris).stream()
                .filter(methodObserver.validState(Level.WARN, (i, term) -> i
                        .namedEntity(term, "term")))
                .collect(Collectors.toMap(EolTerm::uri, term -> term, (first, second) -> first));
    }

    /** The pages the entries link; one read back invalid, or without a page id, is counted at WARN and left out. */
    Map<EolPageId, EolTaxon> pages(MethodObserver methodObserver, Collection<EolPageTraits.Entry> entries) {
        methodObserver.arguments(i -> i
                .notNull(entries, "entries")
                .noNullElements(entries, "entries")
                .noNullElements(entries, EolTaxonPages::traits, "entryTraits"))
                .throwWhenInvalid();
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

    /** The entries' records, a null standing for a missing entry or record; null for no entries. */
    private static @Nullable List<EolTrait> traits(@Nullable Collection<EolPageTraits.Entry> entries) {
        return entries == null ? null : entries.stream()
                .map(entry -> entry == null ? null : entry.trait())
                .toList();
    }
}
