package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolHierarchyEntityCollections.NameMatchCollection;
import com.naturalist.authority.eol.hierarchy.EolHierarchyEntityCollections.TaxonCollection;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.Pages;
import com.naturalist.ddd.NamedValues;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@DomainService
class EolTaxonQueryImpl
        extends AbstractEntityQuery<
        EolTaxonName,
        EolTaxon,
        TaxonCollection,
        EolHierarchyRepository.TaxonRepository>
        implements EolHierarchyQuery.TaxonQuery {

    private static final Comparator<EolTaxon> BY_CANONICAL_NAME = Comparator
            .comparing(EolTaxon::canonicalName, Comparator.nullsLast(Comparator.<String>naturalOrder()))
            .thenComparing(taxon -> NamedValues.value(taxon.name()), Comparator.nullsLast(Comparator.<String>naturalOrder()));

    private static final Comparator<EolSynonym> SYNONYM_BY_CANONICAL_NAME = Comparator
            .comparing(EolSynonym::canonicalName, Comparator.nullsLast(Comparator.<String>naturalOrder()))
            .thenComparing(synonym -> NamedValues.value(synonym.name()), Comparator.nullsLast(Comparator.<String>naturalOrder()));

    private final EolHierarchyRepository.SynonymRepository synonyms;
    private final EolHierarchyQuery.ReleaseQuery releases;

    EolTaxonQueryImpl(EolHierarchyRepository.TaxonRepository repository,
                      EolHierarchyRepository.SynonymRepository synonyms,
                      EolHierarchyQuery.ReleaseQuery releases) {
        super(repository);
        Objects.requireNonNull(synonyms, "synonyms");
        Objects.requireNonNull(releases, "releases");
        this.synonyms = synonyms;
        this.releases = releases;
    }

    @Override
    public TaxonCollection findByNameSet(Set<EolTaxonName> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return TaxonCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public Optional<EolTaxon> byPageId(EolPageId pageId) {
        MethodObserver methodObserver = observer().forMethod("byPageId");
        methodObserver.arguments(i -> i.namedValue(pageId, "pageId"))
                .throwWhenInvalid();
        return repository().getByPageId(pageId)
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "taxon")));
    }

    @Override
    public TaxonCollection byPageIds(Set<EolPageId> pageIds) {
        MethodObserver methodObserver = observer().forMethod("byPageIds");
        methodObserver.arguments(i -> i
                .notNull(pageIds, "pageIds")
                .noNullElements(pageIds, "pageIds"))
                .throwWhenInvalid();
        for (EolPageId pageId : pageIds) {
            methodObserver.arguments(i -> i.namedValue(pageId, "pageIds"))
                    .throwWhenInvalid();
        }
        return TaxonCollection.of(repository().getByPageIds(pageIds));
    }

    @Override
    public Optional<EolLineage> lineage(EolPageId pageId) {
        MethodObserver methodObserver = observer().forMethod("lineage");
        methodObserver.arguments(i -> i.namedValue(pageId, "pageId"))
                .throwWhenInvalid();
        return lineageOf(methodObserver, repository().getLineageByPageId(pageId));
    }

    @Override
    public Map<EolPageId, EolLineage> lineages(Set<EolPageId> pageIds) {
        MethodObserver methodObserver = observer().forMethod("lineages");
        methodObserver.arguments(i -> i
                .notNull(pageIds, "pageIds")
                .noNullElements(pageIds, "pageIds"))
                .throwWhenInvalid();
        for (EolPageId pageId : pageIds) {
            methodObserver.arguments(i -> i.namedValue(pageId, "pageIds"))
                    .throwWhenInvalid();
        }
        Map<EolPageId, EolLineage> lineages = new LinkedHashMap<>();
        for (Map.Entry<EolPageId, List<EolTaxon>> found : repository().getLineagesByPageIds(pageIds).entrySet()) {
            if (!found.getValue().isEmpty()) {
                Optional.of(EolLineage.of(found.getValue()))
                        .filter(methodObserver.validState(Level.WARN, (i, lineage) -> i.readModel(lineage, "lineage")))
                        .ifPresent(lineage -> lineages.put(found.getKey(), lineage));
            }
        }
        return lineages;
    }

    @Override
    public Optional<EolLineage> lineage(EolTaxonName name) {
        MethodObserver methodObserver = observer().forMethod("lineage");
        methodObserver.arguments(i -> i.entityName(name, "name"))
                .throwWhenInvalid();
        return lineageOf(methodObserver, repository().getLineage(name));
    }

    private Optional<EolLineage> lineageOf(MethodObserver methodObserver, List<EolTaxon> rootFirst) {
        if (rootFirst.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(EolLineage.of(rootFirst))
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i.readModel(found, "lineage")));
    }

    @Override
    public Page<EolTaxon> children(EolTaxonName parent, PageRequest request) {
        MethodObserver methodObserver = observer().forMethod("children");
        methodObserver.arguments(i -> i
                .entityName(parent, "parent")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        return Pages.validRows(methodObserver, request, repository().getChildren(parent, request), "child");
    }

    @Override
    public Page<EolTaxon> children(EolPageId parent, PageRequest request) {
        MethodObserver methodObserver = observer().forMethod("children");
        methodObserver.arguments(i -> i
                .namedValue(parent, "parent")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        Optional<EolTaxon> found = repository().getByPageId(parent)
                .filter(methodObserver.validState(Level.WARN, (i, taxon) -> i.namedEntity(taxon, "parent")));
        if (found.isEmpty()) {
            return new Page<>(List.of(), request.pageNumber(), request.pageSize(), 0, false);
        }
        return Pages.validRows(methodObserver, request, repository().getChildren(found.get().name(), request), "child");
    }

    @Override
    public Map<EolPageId, Integer> childCounts(Set<EolPageId> parents) {
        MethodObserver methodObserver = observer().forMethod("childCounts");
        methodObserver.arguments(i -> i
                .notNull(parents, "parents")
                .noNullElements(parents, "parents"))
                .throwWhenInvalid();
        for (EolPageId parent : parents) {
            methodObserver.arguments(i -> i.namedValue(parent, "parents"))
                    .throwWhenInvalid();
        }
        return parents.isEmpty() ? new LinkedHashMap<>() : repository().countChildrenByPageIds(parents);
    }

    /** As {@link #matching}: three selects at most. A homonym is counted, and answered empty. */
    @Override
    public Optional<EolPageId> pageFor(EolSearchName name) {
        MethodObserver methodObserver = observer().forMethod("pageFor");
        methodObserver.arguments(i -> i
                .namedValue(name, "name"))
                .throwWhenInvalid();
        List<EolNameMatch> withPages = matching(name, null).stream()
                .filter(match -> match.accepted().pageId() != null)
                .toList();
        List<EolNameMatch> byOwnName = withPages.stream()
                .filter(match -> match.via() == EolNameMatch.Via.ACCEPTED_NAME)
                .toList();
        List<EolNameMatch> candidates = byOwnName.isEmpty() ? withPages : byOwnName;
        if (candidates.size() > 1) {
            // the name alone cannot say which page is meant: counted, and answered as no page
            methodObserver.refused("nameUnambiguous").observe(Level.INFO);
            return Optional.empty();
        }
        return candidates.stream().findFirst().map(match -> match.accepted().pageId());
    }

    /**
     * Three selects at most: the taxa whose name matches, the synonyms whose name matches, and the accepted
     * taxa of those synonyms that the first select did not already return.
     */
    @Override
    public NameMatchCollection matching(EolSearchName name, @Nullable EolRank rank) {
        MethodObserver methodObserver = observer().forMethod("matching");
        methodObserver.arguments(i -> i
                .namedValue(name, "name")
                .namedValueOrNull(rank, "rank"))
                .throwWhenInvalid();
        List<EolTaxon> accepted = repository().getBySearchName(name, rank).stream()
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "taxon")))
                .sorted(BY_CANONICAL_NAME)
                .toList();
        List<EolSynonym> viaSynonyms = synonyms.getBySearchName(name, rank).stream()
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "synonym")))
                .sorted(SYNONYM_BY_CANONICAL_NAME)
                .toList();

        Set<EolTaxonName> matched = accepted.stream().map(EolTaxon::name).collect(Collectors.toSet());
        Set<EolTaxonName> wanted = new HashSet<>();
        for (EolSynonym synonym : viaSynonyms) {
            if (!matched.contains(synonym.acceptedTaxon())) {
                wanted.add(synonym.acceptedTaxon());
            }
        }
        Map<EolTaxonName, EolTaxon> reached = wanted.isEmpty()
                ? Map.of()
                : repository().getByEntityNameSet(wanted).stream()
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "acceptedTaxon")))
                .collect(Collectors.toMap(EolTaxon::name, taxon -> taxon, (first, second) -> first));
        return NameMatchCollection.of(Rules.matchesOf(methodObserver, accepted, viaSynonyms, reached));
    }

    /**
     * Six selects at most, however many names are proposed: the current release, the taxa and the synonyms
     * matching any proposed name, the accepted taxa reached only through a synonym, and the lineages of every
     * matched taxon (by page id, and by name for those without one). A name matches at its proposed rank, or at
     * any rank where the hierarchy records none.
     */
    @Override
    public EolPlacement place(EolProposedLineage proposed) {
        MethodObserver methodObserver = observer().forMethod("place");
        methodObserver.arguments(i -> i.valueObject(proposed, "proposed"))
                .throwWhenInvalid();
        Optional<EolHierarchyRelease> current = releases.current();
        methodObserver.state(i -> i.isTrue(current.isPresent(), "currentRelease"))
                .throwWhenInvalid(() -> new IllegalStateException("no EOL hierarchy release is imported"));
        return place(proposed, current.orElseThrow());
    }

    /** Five selects at most: those of {@link #place(EolProposedLineage)}, without the current release. */
    @Override
    public EolPlacement place(EolProposedLineage proposed, EolHierarchyRelease release) {
        MethodObserver methodObserver = observer().forMethod("place");
        methodObserver.arguments(i -> i
                .valueObject(proposed, "proposed")
                .namedEntity(release, "release"))
                .throwWhenInvalid();

        List<Map.Entry<EolRank, String>> deepestFirst = proposed.deepestFirst();
        List<List<EolNameMatch>> matches = matchesOf(methodObserver, deepestFirst);
        Map<EolTaxonName, EolLineage> lineages = lineagesOf(methodObserver, matches);
        return Rules.placement(methodObserver, deepestFirst, matches, lineages, release.name());
    }

    /**
     * The same six selects at most as {@link #place}, for every proposal together: the names of all of them are matched
     * at once and the lineages of every match read at once, then each proposal is placed over those rows alone, by
     * the same rules.
     */
    @Override
    public Map<EolProposedLineage, EolPlacement> placeAll(Set<EolProposedLineage> proposed) {
        MethodObserver methodObserver = observer().forMethod("placeAll");
        methodObserver.arguments(i -> i
                .observableCollection(proposed, "proposed"))
                .throwWhenInvalid();
        Map<EolProposedLineage, EolPlacement> placements = new LinkedHashMap<>();
        if (proposed.isEmpty()) {
            return placements;
        }
        Optional<EolHierarchyRelease> current = releases.current();
        methodObserver.state(i -> i.isTrue(current.isPresent(), "currentRelease"))
                .throwWhenInvalid(() -> new IllegalStateException("no EOL hierarchy release is imported"));
        EolReleaseName release = current.orElseThrow().name();

        // every proposal's names, one after another; each proposal's own run is found again by its offset
        List<EolProposedLineage> lineages = List.copyOf(proposed);
        List<Map.Entry<EolRank, String>> allNames = new ArrayList<>();
        List<Integer> offsets = new ArrayList<>();
        for (EolProposedLineage lineage : lineages) {
            offsets.add(allNames.size());
            allNames.addAll(lineage.deepestFirst());
        }
        List<List<EolNameMatch>> matches = matchesOf(methodObserver, allNames);
        Map<EolTaxonName, EolLineage> lineagesByTaxon = lineagesOf(methodObserver, matches);
        for (int at = 0; at < lineages.size(); at++) {
            int from = offsets.get(at);
            int to = at + 1 < lineages.size() ? offsets.get(at + 1) : allNames.size();
            placements.put(lineages.get(at), Rules.placement(methodObserver, allNames.subList(from, to),
                    matches.subList(from, to), lineagesByTaxon, release));
        }
        return placements;
    }

    /** Each proposed name's matches, in the order given, from three selects for all the names together. */
    private List<List<EolNameMatch>> matchesOf(MethodObserver methodObserver,
                                               List<Map.Entry<EolRank, String>> deepestFirst) {
        Set<EolSearchName> names = deepestFirst.stream()
                .map(entry -> EolSearchName.of(entry.getValue()))
                .collect(Collectors.toSet());
        List<EolTaxon> taxa = repository().getBySearchNames(names).stream()
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "taxon")))
                .sorted(BY_CANONICAL_NAME)
                .toList();
        List<EolSynonym> viaSynonyms = synonyms.getBySearchNames(names).stream()
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "synonym")))
                .sorted(SYNONYM_BY_CANONICAL_NAME)
                .toList();
        Map<EolTaxonName, EolTaxon> reached = new HashMap<>();
        for (EolTaxon taxon : taxa) {
            reached.put(taxon.name(), taxon);
        }
        Set<EolTaxonName> wanted = new HashSet<>();
        for (EolSynonym synonym : viaSynonyms) {
            if (!reached.containsKey(synonym.acceptedTaxon())) {
                wanted.add(synonym.acceptedTaxon());
            }
        }
        if (!wanted.isEmpty()) {
            repository().getByEntityNameSet(wanted).stream()
                    .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "acceptedTaxon")))
                    .forEach(taxon -> reached.putIfAbsent(taxon.name(), taxon));
        }
        return Rules.matchesByName(methodObserver, deepestFirst, taxa, viaSynonyms, reached);
    }

    /**
     * The lineage of every matched taxon, keyed by taxon: one select for those with a page id, one by name for
     * the rest. A matched taxon whose lineage cannot be read is our own data out of step, and is left out.
     */
    private Map<EolTaxonName, EolLineage> lineagesOf(MethodObserver methodObserver, List<List<EolNameMatch>> matches) {
        Map<EolPageId, EolTaxonName> byPageId = new HashMap<>();
        Set<EolTaxonName> withoutPageId = new HashSet<>();
        for (List<EolNameMatch> found : matches) {
            for (EolNameMatch match : found) {
                if (match.accepted().pageId() != null) {
                    byPageId.put(match.accepted().pageId(), match.accepted().name());
                } else {
                    withoutPageId.add(match.accepted().name());
                }
            }
        }
        Map<EolTaxonName, EolLineage> lineages = new HashMap<>();
        if (!byPageId.isEmpty()) {
            lineages(byPageId.keySet()).forEach((pageId, lineage) -> lineages.put(byPageId.get(pageId), lineage));
        }
        if (!withoutPageId.isEmpty()) {
            for (Map.Entry<EolTaxonName, List<EolTaxon>> found : repository().getLineages(withoutPageId).entrySet()) {
                if (!found.getValue().isEmpty()) {
                    Optional.of(EolLineage.of(found.getValue()))
                            .filter(methodObserver.validState(Level.WARN, (i, lineage) -> i.readModel(lineage, "lineage")))
                            .ifPresent(lineage -> lineages.put(found.getKey(), lineage));
                }
            }
        }
        int matched = byPageId.size() + withoutPageId.size();
        methodObserver.state(i -> i.isTrue(lineages.size() == matched, "everyLineageFound"))
                .observe(Level.WARN);
        return lineages;
    }

    /**
     * The rules of matching and placing over rows already read: plain helpers, not query methods, so the batched
     * reads may apply them per name.
     */
    private static final class Rules {

        private Rules() {
        }

        /**
         * The matches of one name: its accepted taxa first, then each taxon reached only through a synonym, once.
         * {@code reached} holds the synonyms' accepted taxa; it may hold more.
         */
        static List<EolNameMatch> matchesOf(MethodObserver methodObserver, List<EolTaxon> accepted,
                                            List<EolSynonym> viaSynonyms, Map<EolTaxonName, EolTaxon> reached) {
            Set<EolTaxonName> matched = accepted.stream().map(EolTaxon::name).collect(Collectors.toSet());
            List<EolNameMatch> matches = new ArrayList<>();
            for (EolTaxon taxon : accepted) {
                matches.add(new EolNameMatch(taxon, EolNameMatch.Via.ACCEPTED_NAME, null));
            }
            Map<EolTaxonName, EolNameMatch> bySynonym = new LinkedHashMap<>();
            for (EolSynonym synonym : viaSynonyms) {
                EolTaxon target = reached.get(synonym.acceptedTaxon());
                if (matched.contains(synonym.acceptedTaxon())) {
                    continue;
                }
                // a synonym whose accepted taxon is not stored is our own data out of step
                methodObserver.state(i -> i.notNull(target, "acceptedTaxonFound"))
                        .observe(Level.WARN);
                if (target != null) {
                    bySynonym.putIfAbsent(target.name(), new EolNameMatch(target, EolNameMatch.Via.SYNONYM, synonym));
                }
            }
            matches.addAll(bySynonym.values());
            return matches;
        }

        /** Each proposed name's matches among the rows read for all of them, in the order the names are given. */
        static List<List<EolNameMatch>> matchesByName(MethodObserver methodObserver,
                                                      List<Map.Entry<EolRank, String>> deepestFirst,
                                                      List<EolTaxon> taxa, List<EolSynonym> viaSynonyms,
                                                      Map<EolTaxonName, EolTaxon> reached) {
            List<List<EolNameMatch>> matches = new ArrayList<>();
            for (Map.Entry<EolRank, String> entry : deepestFirst) {
                String key = EolSearchName.of(entry.getValue()).matchKey();
                List<EolTaxon> accepted = taxa.stream()
                        .filter(taxon -> EolSearchName.of(taxon.canonicalName()).matchKey().equals(key))
                        .filter(taxon -> atRank(entry.getKey(), taxon.rank()))
                        .toList();
                List<EolSynonym> bySynonym = viaSynonyms.stream()
                        .filter(synonym -> EolSearchName.of(synonym.canonicalName()).matchKey().equals(key))
                        .filter(synonym -> atRank(entry.getKey(), synonym.rank()))
                        .toList();
                matches.add(matchesOf(methodObserver, accepted, bySynonym, reached));
            }
            return matches;
        }

        /** A name proposed at a rank matches a taxon or synonym of that rank, or of none recorded. */
        static boolean atRank(EolRank proposed, @Nullable EolRank recorded) {
            return recorded == null || recorded.equals(proposed);
        }

        /**
         * Tries the names deepest first. A name with several matches keeps those whose lineage holds the higher
         * names; the first left with one match places the proposal. Names below it are unknown or ambiguous,
         * names above it are compared with its lineage.
         */
        static EolPlacement placement(MethodObserver methodObserver, List<Map.Entry<EolRank, String>> deepestFirst,
                                      List<List<EolNameMatch>> matches, Map<EolTaxonName, EolLineage> lineages,
                                      EolReleaseName release) {
            EolFinding[] findings = new EolFinding[deepestFirst.size()];
            EolNameMatch placed = null;
            int placedAt = deepestFirst.size();
            for (int at = 0; at < deepestFirst.size() && placed == null; at++) {
                List<EolNameMatch> found = matches.get(at).stream()
                        .filter(match -> lineages.containsKey(match.accepted().name()))
                        .toList();
                List<List<EolNameMatch>> higher = matches.subList(at + 1, matches.size());
                List<EolNameMatch> fitting = found.size() < 2 ? found : found.stream()
                        .filter(match -> holdsHigherNames(lineages.get(match.accepted().name()), higher, deepestFirst))
                        .toList();
                if (fitting.size() == 1) {
                    placed = fitting.getFirst();
                    placedAt = at;
                } else {
                    findings[at] = new EolFinding(deepestFirst.get(at).getKey(), deepestFirst.get(at).getValue(),
                            found.isEmpty() ? EolFinding.Kind.UNKNOWN : EolFinding.Kind.AMBIGUOUS, null);
                }
            }
            if (placed == null) {
                // nothing EOL knows matched: an outcome, not a failure
                methodObserver.refused("placed").observe(Level.INFO);
                return new EolPlacement(null, null, inRankOrder(findings), release);
            }
            EolLineage lineage = lineages.get(placed.accepted().name());
            findings[placedAt] = new EolFinding(deepestFirst.get(placedAt).getKey(),
                    deepestFirst.get(placedAt).getValue(), kindOf(placed), placed.accepted().name());
            for (int at = placedAt + 1; at < deepestFirst.size(); at++) {
                findings[at] = againstLineage(deepestFirst.get(at), matches.get(at), lineage);
            }
            return new EolPlacement(placed.accepted(), lineage, inRankOrder(findings), release);
        }

        /**
         * True when the lineage holds each higher proposed name it has a step of that name's rank for: one of the
         * name's matched taxa is a step of it. Higher names that matched nothing, and ranks the lineage has no
         * step of, are not held against it.
         */
        static boolean holdsHigherNames(EolLineage lineage, List<List<EolNameMatch>> higher,
                                        List<Map.Entry<EolRank, String>> deepestFirst) {
            int offset = deepestFirst.size() - higher.size();
            for (int at = 0; at < higher.size(); at++) {
                EolRank rank = deepestFirst.get(offset + at).getKey();
                boolean ranked = lineage.steps().stream().anyMatch(step -> rank.equals(step.rank()));
                if (ranked && !higher.get(at).isEmpty() && stepOf(lineage, higher.get(at)).isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        /** The first match whose accepted taxon is a step of the lineage. */
        static Optional<EolNameMatch> stepOf(EolLineage lineage, List<EolNameMatch> matches) {
            Set<EolTaxonName> steps = lineage.steps().stream().map(EolLineage.Step::taxon).collect(Collectors.toSet());
            return matches.stream().filter(match -> steps.contains(match.accepted().name())).findFirst();
        }

        /** A higher proposed name against the placed lineage: found in it, or disagreeing, or unknown. */
        static EolFinding againstLineage(Map.Entry<EolRank, String> proposed, List<EolNameMatch> matches,
                                         EolLineage lineage) {
            Optional<EolNameMatch> inLineage = stepOf(lineage, matches);
            if (inLineage.isPresent()) {
                return new EolFinding(proposed.getKey(), proposed.getValue(), kindOf(inLineage.get()),
                        inLineage.get().accepted().name());
            }
            if (matches.isEmpty()) {
                return new EolFinding(proposed.getKey(), proposed.getValue(), EolFinding.Kind.UNKNOWN, null);
            }
            EolTaxonName resolved = matches.size() == 1 ? matches.getFirst().accepted().name() : null;
            return new EolFinding(proposed.getKey(), proposed.getValue(), EolFinding.Kind.DISAGREES, resolved);
        }

        static EolFinding.Kind kindOf(EolNameMatch match) {
            return match.via() == EolNameMatch.Via.SYNONYM ? EolFinding.Kind.SYNONYM : EolFinding.Kind.ACCEPTED;
        }

        /** The findings from the highest rank down, as the proposal reads. */
        static List<EolFinding> inRankOrder(EolFinding[] deepestFirst) {
            List<EolFinding> findings = new ArrayList<>(Arrays.asList(deepestFirst));
            Collections.reverse(findings);
            return List.copyOf(findings);
        }
    }
}
