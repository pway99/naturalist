package com.naturalist.authority.eol;

import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.EolRankEntityCollections.RankFactsCollection;
import com.naturalist.authority.eol.hierarchy.EolHierarchyEntityCollections.TaxonCollection;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.authority.eol.traits.EolPageTraits;
import com.naturalist.authority.eol.traits.EolTerm;
import com.naturalist.authority.eol.traits.EolTermUri;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.PageTraitsCollection;
import com.naturalist.authority.eol.traits.EolTraitQuery;
import com.naturalist.authority.eol.traits.EolTraitValue;
import com.naturalist.ddd.NamedValues;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.ResilienceExempt;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * {@link EolRankSource} over our own imports of EOL's Dynamic Hierarchy and TraitBank.
 *
 * <p>The text is the facts and nothing else: the taxon and its lineage, its direct child count, and the TraitBank
 * facts of the page (own and inherited), each value standing on a line of its predicate beside the dataset that
 * states it, since a dataset may cover one region only. Every value is cited by its record's attribution; a fact
 * whose attribution fails its rules is left out, since a value without a citation would break the rule that every
 * fact is cited. Predicates that only count a database's holdings
 * ({@link #BOOKKEEPING}) say nothing about the taxon and are left out.
 */
@DomainService
@ResilienceExempt(reason = "reads our own Postgres imports of EOL's Dynamic Hierarchy and TraitBank; makes no network call")
class EolRankSourceImpl implements EolRankSource {

    /** Predicates that count records held elsewhere (GBIF, BOLD, GenBank, ...); they describe a database, not a taxon. */
    static final Set<EolTermUri> BOOKKEEPING = Set.of(
            EolTermUri.of("http://eol.org/schema/terms/NumberRecordsInGBIF"),
            EolTermUri.of("http://eol.org/schema/terms/NumberOfiNaturalistObservations"),
            EolTermUri.of("http://eol.org/schema/terms/NumberOfRGiNatObservations"),
            EolTermUri.of("http://eol.org/schema/terms/fossilOccPBDB"),
            EolTermUri.of("http://eol.org/schema/terms/NumberSpecimensInGGBN"),
            EolTermUri.of("http://eol.org/schema/terms/NumberDNARecordsInGGBN"),
            EolTermUri.of("http://eol.org/schema/terms/NumberPublicRecordsInBOLD"),
            EolTermUri.of("http://eol.org/schema/terms/NumberRecordsInBOLD"),
            EolTermUri.of("http://eol.org/schema/terms/NumberReferencesInBHL"),
            EolTermUri.of("http://eol.org/schema/terms/NumberOfSequencesInGenBank"),
            EolTermUri.of("http://eol.org/schema/terms/NewSpeciesDescribed1999to2008"),
            EolTermUri.of("http://eol.org/schema/terms/ReferenceInBHL"),
            EolTermUri.of("http://eol.org/schema/terms/RecordInBOLD"),
            EolTermUri.of("http://eol.org/schema/terms/SequenceInGenBank"),
            EolTermUri.of("http://eol.org/schema/terms/RecordInGBIF"),
            EolTermUri.of("http://eol.org/schema/terms/SpecimensInGGBN"),
            EolTermUri.of("http://eol.org/schema/terms/TypeSpecimenRepository"),
            EolTermUri.of("http://rs.tdwg.org/dwc/terms/decimalLatitude"),
            EolTermUri.of("http://rs.tdwg.org/dwc/terms/decimalLongitude"));

    private static final Observer observer = Observer.forClass(EolRankSourceImpl.class);

    private final EolHierarchyQuery hierarchy;
    private final EolTraitQuery traits;

    EolRankSourceImpl(EolHierarchyQuery hierarchy, EolTraitQuery traits) {
        this.hierarchy = hierarchy;
        this.traits = traits;
    }

    @Override
    public RankFactsCollection factsFor(Set<EolPageId> pages) {
        MethodObserver methodObserver = observer.forMethod("factsFor");
        checkPages(methodObserver, pages);
        if (pages.isEmpty()) {
            return RankFactsCollection.empty();
        }
        // one read each for the lineages, the child counts and the facts of every page, then one for the names
        return facts(methodObserver, pages, hierarchy.taxa().lineages(pages));
    }

    /** Reads no lineage: each page's is {@code lineage} cut at its step; a page with no step on it is left out. */
    @Override
    public RankFactsCollection factsFor(EolLineage lineage, Set<EolPageId> pages) {
        MethodObserver methodObserver = observer.forMethod("factsFor");
        methodObserver.arguments(i -> i
                .readModel(lineage, "lineage"))
                .throwWhenInvalid();
        checkPages(methodObserver, pages);
        Map<EolPageId, EolLineage> lineages = new LinkedHashMap<>();
        List<EolLineage.Step> steps = lineage.steps();
        for (int i = 0; i < steps.size(); i++) {
            EolPageId page = steps.get(i).pageId();
            if (page != null && pages.contains(page)) {
                lineages.putIfAbsent(page, new EolLineage(List.copyOf(steps.subList(0, i + 1))));
            }
        }
        if (lineages.isEmpty()) {
            return RankFactsCollection.empty();
        }
        // one read each for the child counts and the facts of every page, then one for the names
        return facts(methodObserver, lineages.keySet(), lineages);
    }

    private static void checkPages(MethodObserver methodObserver, Set<EolPageId> pages) {
        methodObserver.arguments(i -> i
                .namedValueCollection(pages, "pages"))
                .throwWhenInvalid();
    }

    /** The facts of the pages, from their lineages as read or cut. */
    private RankFactsCollection facts(MethodObserver methodObserver, Set<EolPageId> pages,
                                      Map<EolPageId, EolLineage> lineages) {
        List<EolRankFacts> facts = new ArrayList<>();
        Set<EolPageId> inHierarchy = new LinkedHashSet<>();
        for (EolPageId page : pages) {
            if (methodObserver.state(s -> s
                    .isTrue(lineages.containsKey(page), "pageInHierarchy"))
                    .observe(Level.INFO)
                    .isNotValid()) {
                continue;
            }
            // a lineage that fails its own rules leaves its page out, as the page the hierarchy does not hold
            if (!methodObserver.state(s -> s
                    .readModel(lineages.get(page), "lineage"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                inHierarchy.add(page);
            }
        }
        if (inHierarchy.isEmpty()) {
            return RankFactsCollection.empty();
        }
        Map<EolPageId, Integer> childCounts = hierarchy.taxa().childCounts(inHierarchy);
        PageTraitsCollection read = traits.pageTraits().forPages(inHierarchy);
        Map<EolPageId, EolPageTraits> pageTraits = new LinkedHashMap<>();
        Map<EolPageId, List<EolPageTraits.Group>> groups = new LinkedHashMap<>();
        for (EolPageId page : inHierarchy) {
            Optional<EolPageTraits> ofPage = read.forPage(page);
            if (methodObserver.state(s -> s
                    .isPresent(ofPage, "pageTraits"))
                    .observe(Level.INFO)
                    .isNotValid()) {
                continue;
            }
            pageTraits.put(page, ofPage.get());
            // a page whose views disagree (terms not under their own URI, an inherited entry on the wrong page) states
            // no facts: its groups are not read, and the page keeps its lineage and child count
            if (methodObserver.state(s -> s
                    .isTrue(pageTraits.get(page), EolPageTraits::termsKeyedByTheirUri, "termsKeyedByTheirUri")
                    .isTrue(pageTraits.get(page), EolPageTraits::inheritedFromMatchesRecordPage,
                            "inheritedFromMatchesRecordPage"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                continue;
            }
            // a group whose predicate or counts fail, or an entry that fails its rules, is left out alone: the rest of
            // the page stands
            groups.put(page, pageTraits.get(page).groups().stream()
                    .filter(methodObserver.validState(Level.WARN, (s, group) -> s
                            .namedEntity(group, EolPageTraits.Group::predicate, "predicate")
                            .atLeast(group, EolPageTraits.Group::ownCount, 0, "ownCount")
                            .atLeast(group, EolPageTraits.Group::inheritedCount, 0, "inheritedCount")
                            .isTrue(group, EolPageTraits.Group::entriesStatePredicate, "entriesStatePredicate")))
                    .filter(group -> !BOOKKEEPING.contains(group.predicate().uri()))
                    .map(group -> new EolPageTraits.Group(group.predicate(), group.ownCount(), group.inheritedCount(),
                            group.first().stream()
                                    .filter(methodObserver.validState(Level.WARN, (s, entry) -> s
                                            .valueObject(entry, "entry")))
                                    .toList()))
                    .toList());
        }
        Map<EolPageId, EolTaxon> names = pageNames(methodObserver,
                groups.values().stream().flatMap(List::stream).toList());
        for (EolPageId page : inHierarchy) {
            StringBuilder text = new StringBuilder(describe(page, lineages.get(page)))
                    .append("\nIt has ").append(childCounts.getOrDefault(page, 0))
                    .append(" direct child taxa in the hierarchy.");
            List<OnlineSource> citations = new ArrayList<>();
            if (groups.containsKey(page)) {
                appendFacts(methodObserver, text, citations, groups.get(page), pageTraits.get(page), names);
            }
            facts.add(new EolRankFacts(page, text.toString(), distinct(citations)));
        }
        return RankFactsCollection.of(facts);
    }

    /**
     * The citations once each, in the order first met: facts of one resource share its citation. One that breaks its
     * own rules is counted and left out: the library could not hold it, and the page's facts stand.
     */
    static List<OnlineSource> distinct(List<OnlineSource> citations) {
        MethodObserver methodObserver = observer.forMethod("distinct");
        methodObserver.arguments(i -> i
                .notNull(citations, "citations"))
                .throwWhenInvalid();
        return citations.stream()
                .filter(methodObserver.validArguments(Level.WARN, (i, citation) -> i.namedEntity(citation, "citation")))
                .distinct()
                .toList();
    }

    /**
     * The page's TraitBank facts as lines of the text, with the citation of each value stated. A line gathers its
     * values by source dataset, names each dataset once after its values, and says when it shows only some of the
     * predicate's records.
     */
    private static void appendFacts(MethodObserver methodObserver, StringBuilder text, List<OnlineSource> citations,
                                    List<EolPageTraits.Group> groups, EolPageTraits pageTraits,
                                    Map<EolPageId, EolTaxon> names) {
        List<String> lines = new ArrayList<>();
        for (EolPageTraits.Group group : groups) {
            Map<String, List<EolPageTraits.Entry>> byDataset = group.first().stream()
                    .collect(Collectors.groupingBy(entry -> entry.attribution().resourceTitle(),
                            LinkedHashMap::new, Collectors.toList()));
            List<String> datasets = new ArrayList<>();
            byDataset.forEach((dataset, entries) -> {
                List<String> values = new ArrayList<>();
                for (EolPageTraits.Entry entry : entries) {
                    String value = render(entry.trait().value(), pageTraits.terms(), names);
                    if (entry.inheritedFrom() != null) {
                        value += " (inherited from " + pageName(entry.inheritedFrom(), names) + ")";
                    }
                    values.add(value);
                    citations.add(entry.attribution().citation());
                }
                datasets.add(String.join("; ", values) + " [" + dataset + "]");
            });
            if (!datasets.isEmpty()) {
                lines.add("- " + label(group.predicate()) + shownOf(group) + ": " + String.join("; ", datasets));
            }
        }
        if (!lines.isEmpty()) {
            text.append("\nFacts from EOL TraitBank:\n").append(String.join("\n", lines));
        }
    }

    /** How many of the predicate's records, own and inherited, the group shows; empty when it shows them all. */
    private static String shownOf(EolPageTraits.Group group) {
        int shown = group.first().size();
        int all = group.ownCount() + group.inheritedCount();
        return shown < all ? " (" + shown + " of " + all + " records)" : "";
    }

    /** The taxon of every page the facts name, read together. */
    private Map<EolPageId, EolTaxon> pageNames(MethodObserver methodObserver, List<EolPageTraits.Group> groups) {
        Set<EolPageId> pages = new LinkedHashSet<>();
        for (EolPageTraits.Group group : groups) {
            for (EolPageTraits.Entry entry : group.first()) {
                if (entry.trait().value() instanceof EolTraitValue.PageValue linked) {
                    pages.add(linked.page());
                }
                if (entry.inheritedFrom() != null) {
                    pages.add(entry.inheritedFrom());
                }
            }
        }
        if (pages.isEmpty()) {
            return Map.of();
        }
        TaxonCollection found = hierarchy.taxa().byPageIds(pages);
        Map<EolPageId, EolTaxon> byPage = new HashMap<>();
        found.stream()
                .filter(methodObserver.validState(Level.WARN, (s, taxon) -> s.namedEntity(taxon, "linkedTaxon")))
                .forEach(taxon -> byPage.put(taxon.pageId(), taxon));
        return byPage;
    }

    /** A value as the console's fact row shows it: a term's label, a measurement with its units, text, a page's name. */
    private static String render(EolTraitValue value, Map<EolTermUri, EolTerm> terms, Map<EolPageId, EolTaxon> names) {
        return switch (value) {
            case EolTraitValue.TermValue term -> label(term.term(), terms);
            case EolTraitValue.Measurement measurement -> measurement.units() == null
                    ? measurement.measurement()
                    : measurement.measurement() + " " + label(measurement.units(), terms);
            case EolTraitValue.Literal literal -> literal.text();
            case EolTraitValue.PageValue linked -> pageName(linked.page(), names);
        };
    }

    private static String label(EolTerm predicate) {
        return predicate.label() == null || predicate.label().isBlank()
                ? String.valueOf(NamedValues.value(predicate.uri()))
                : predicate.label();
    }

    private static String label(EolTermUri uri, Map<EolTermUri, EolTerm> terms) {
        EolTerm term = terms.get(uri);
        return term == null ? String.valueOf(NamedValues.value(uri)) : label(term);
    }

    private static String pageName(@Nullable EolPageId page, Map<EolPageId, EolTaxon> names) {
        EolTaxon taxon = names.get(page);
        return taxon == null ? "EOL page " + NamedValues.value(page) : taxon.canonicalName();
    }

    /** The facts the hierarchy holds about a page's taxon, as plain sentences. */
    private static String describe(EolPageId pageId, EolLineage lineage) {
        EolLineage.Step taxon = lineage.steps().getLast();
        String rank = taxon.rank() != null ? NamedValues.value(taxon.rank()) : "unranked taxon";
        String path = lineage.steps().stream()
                .map(EolLineage.Step::canonicalName)
                .collect(Collectors.joining(" > "));
        return taxon.canonicalName() + " is a " + rank + " in the Encyclopedia of Life's Dynamic Hierarchy (EOL page "
                + NamedValues.value(pageId) + ").\nIts lineage, from Life down: " + path + ".";
    }
}
