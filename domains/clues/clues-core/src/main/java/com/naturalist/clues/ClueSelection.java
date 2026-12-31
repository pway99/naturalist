package com.naturalist.clues;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.traits.EolPartner;
import com.naturalist.authority.eol.traits.EolPartner.Side;
import com.naturalist.authority.eol.traits.EolPartnerSearch;
import com.naturalist.authority.eol.traits.EolTermUri;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.PartnerCollection;
import com.naturalist.authority.eol.traits.EolTraitName;
import com.naturalist.catalog.CataloguedOrganism;
import com.naturalist.catalog.DisplayName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.OrganismGroup;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.ScientificName;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Which three clues an organism gets. The rules, in order: {@code domains/clues/CLAUDE.md}. The answer depends on the
 * records alone, whatever order they come in: no clock and no chance.
 *
 * <p>It is asked twice, because the names of the uncatalogued are read in between, for the few that can still be
 * chosen: {@link #shortlist}, then {@link #choose}.
 */
final class ClueSelection {

    /** How many candidates of each kind are kept before the names of the uncatalogued are read. */
    static final int KEPT_PER_KIND = 12;

    private static final Observer observer = Observer.forClass(ClueSelection.class);

    private static final EolPageId ANIMALS = EolPageId.of("1");
    private static final EolPageId PEOPLE = EolPageId.of("327955");

    private static final String RELATIONS = "http://purl.obolibrary.org/obo/";
    private static final EolTermUri PREYS_ON = EolTermUri.of(RELATIONS + "RO_0002439");
    private static final EolTermUri EATS = EolTermUri.of(RELATIONS + "RO_0002470");
    private static final EolTermUri VISITS_FLOWERS_OF = EolTermUri.of(RELATIONS + "RO_0002622");
    private static final EolTermUri HAS_HOST = EolTermUri.of(RELATIONS + "RO_0002454");

    /**
     * The first words of the only sources that collect what larvae feed on, and nothing else: Ferrer-Paris and others
     * (2014), the Natural History Museum's HOSTS, and Saito and others (2016). No record says a life stage, so only
     * theirs may say "its young".
     */
    private static final Set<String> LARVAL_SOURCES =
            Set.of("Ferrer-Paris, José R.", "Gaden S. Robinson; Phillip R. Ackery", "Saito MU,");

    /** Catalogued first, then the best recorded, then the lowest page id, which is a number. */
    private static final Comparator<ClueCandidate> BEST_FIRST = Comparator
            .comparing(ClueCandidate::catalogued, Comparator.reverseOrder())
            .thenComparing(ClueCandidate::standing, Comparator.reverseOrder())
            .thenComparing(candidate -> Long.valueOf(NamedValues.value(candidate.partner())));

    /**
     * Which records make a clue of a kind.
     *
     * @param side      where the organism on the page stands in them
     * @param larval    whether only partners the larval sources record count
     * @param contested whether a partner recorded as often the other way round is dropped
     * @param animal    whether the answer must be an animal; otherwise it must not be
     */
    private record Rule(Side side, Set<EolTermUri> predicates, boolean larval, boolean contested, boolean animal) {
    }

    private static final Map<ClueKind, Rule> RULES = new EnumMap<>(Map.of(
            ClueKind.EATEN_BY, new Rule(Side.OBJECT, Set.of(PREYS_ON, EATS), false, true, true),
            ClueKind.FLOWERS, new Rule(Side.SUBJECT, Set.of(VISITS_FLOWERS_OF), false, false, false),
            ClueKind.YOUNG_ON, new Rule(Side.SUBJECT, Set.of(EATS, HAS_HOST), true, false, false),
            ClueKind.VISITORS, new Rule(Side.OBJECT, Set.of(VISITS_FLOWERS_OF), false, false, true),
            ClueKind.YOUNG_OF, new Rule(Side.OBJECT, Set.of(EATS, HAS_HOST), true, false, true),
            ClueKind.EATS, new Rule(Side.SUBJECT, Set.of(PREYS_ON, EATS), false, true, true)));

    /** The records between the page and one partner that a rule reads, added up over its predicates. */
    private record Tally(int records, int larval, @Nullable EolTraitName first, @Nullable EolTraitName firstLarval) {

        private static final Tally NONE = new Tally(0, 0, null, null);

        private Tally plus(EolPartner partner) {
            return new Tally(records + partner.records(), larval + partner.fromSources(),
                    lower(first, partner.first()), lower(firstLarval, partner.firstFromSources()));
        }

        private static @Nullable EolTraitName lower(@Nullable EolTraitName one, @Nullable EolTraitName other) {
            if (one == null) return other;
            return other == null || NamedValues.value(one).compareTo(NamedValues.value(other)) <= 0 ? one : other;
        }
    }

    private ClueSelection() {
    }

    /** What to ask EOL about {@code page}, once, for every kind of clue. */
    static EolPartnerSearch searchFor(EolPageId page) {
        observer.arguments("searchFor", i -> i
                .namedValue(page, "page"))
                .throwWhenInvalid();
        return new EolPartnerSearch(page, Set.of(PREYS_ON, EATS, VISITS_FLOWERS_OF, HAS_HOST), LARVAL_SOURCES);
    }

    /**
     * The first {@link #KEPT_PER_KIND} candidates of each kind {@code focus} is asked about, kind by kind and best first.
     *
     * @param partners   who EOL records with the focus, as {@link #searchFor} asks
     * @param catalogued the catalogue entry on each partner's page, where there is one
     * @param linked     the entries the web already links to the focus, which are no mystery
     */
    static List<ClueCandidate> shortlist(CataloguedOrganism focus, PartnerCollection partners,
                                         Map<EolPageId, CataloguedOrganism> catalogued, Set<EntityRef> linked) {
        MethodObserver methodObserver = observer.forMethod("shortlist");
        methodObserver.arguments(i -> i
                .valueObject(focus, "focus")
                .notNull(partners, "partners")
                .entries(catalogued, "catalogued",
                        (c, page) -> c.namedValue(page, "page"),
                        (c, organism) -> c.valueObject(organism, "organism"))
                .valueObjectCollection(linked, "linked"))
                .throwWhenInvalid();
        // a broken partner is counted and left out; the rest still make clues
        List<EolPartner> others = partners.stream()
                .filter(methodObserver.validArguments(Level.WARN, (i, partner) -> i.readModel(partner, "partner")))
                .filter(partner -> !partner.partner().equals(focus.page()) && !partner.partner().equals(PEOPLE))
                .toList();
        List<ClueCandidate> shortlist = new ArrayList<>();
        for (ClueKind kind : askedOf(focus.group())) {
            candidates(kind, others, catalogued).stream()
                    .filter(candidate -> candidate.organism() == null || !linked.contains(candidate.organism().ref()))
                    .sorted(BEST_FIRST)
                    .limit(KEPT_PER_KIND)
                    .forEach(shortlist::add);
        }
        return List.copyOf(shortlist);
    }

    /** The pages EOL is asked to name: those of the candidates no catalogue entry stands on. */
    static Set<EolPageId> pagesToName(List<ClueCandidate> shortlist) {
        observer.arguments("pagesToName", i -> i
                .valueObjectCollection(shortlist, "shortlist"))
                .throwWhenInvalid();
        Set<EolPageId> pages = new LinkedHashSet<>();
        shortlist.stream()
                .filter(candidate -> !candidate.catalogued())
                .forEach(candidate -> pages.add(candidate.partner()));
        return pages;
    }

    /**
     * At most three of {@code shortlist}: one of each kind in {@link ClueKind} order, then a second of each. A candidate
     * without a name, or an animal where a plant belongs, or the other way round, is passed over.
     *
     * @param lineages the lineage of each page {@link #pagesToName} asks for, where EOL has one
     */
    static List<ChosenClue> choose(List<ClueCandidate> shortlist, Map<EolPageId, EolLineage> lineages) {
        MethodObserver methodObserver = observer.forMethod("choose");
        methodObserver.arguments(i -> i
                .valueObjectCollection(shortlist, "shortlist")
                .notNull(lineages, "lineages"))
                .throwWhenInvalid();
        // a broken lineage names nothing: it is counted and left out, and the rest still make clues
        Map<EolPageId, EolLineage> readable = new HashMap<>();
        lineages.entrySet().stream()
                .filter(methodObserver.validArguments(Level.WARN, (i, entry) -> i
                        .namedValue(entry.getKey(), "page")
                        .readModel(entry.getValue(), "lineage")))
                .forEach(entry -> readable.put(entry.getKey(), entry.getValue()));
        Map<ClueKind, List<ChosenClue>> byKind = new EnumMap<>(ClueKind.class);
        for (ClueCandidate candidate : shortlist) {
            named(candidate, readable)
                    .ifPresent(clue -> byKind.computeIfAbsent(clue.kind(), k -> new ArrayList<>()).add(clue));
        }
        List<ChosenClue> chosen = new ArrayList<>();
        for (int round = 0; round < Clues.MOST; round++) {
            for (List<ChosenClue> ofKind : byKind.values()) {
                if (round < ofKind.size() && chosen.size() < Clues.MOST) {
                    chosen.add(ofKind.get(round));
                }
            }
        }
        return List.copyOf(chosen);
    }

    private static List<ClueKind> askedOf(OrganismGroup group) {
        return switch (group) {
            case PLANT -> List.of(ClueKind.VISITORS, ClueKind.YOUNG_OF);
            case INSECT -> List.of(ClueKind.EATEN_BY, ClueKind.FLOWERS, ClueKind.YOUNG_ON, ClueKind.EATS);
            case ARACHNID, BIRD, REPTILE -> List.of(ClueKind.EATEN_BY, ClueKind.FLOWERS, ClueKind.EATS);
        };
    }

    private static List<ClueCandidate> candidates(ClueKind kind, List<EolPartner> partners,
                                                  Map<EolPageId, CataloguedOrganism> catalogued) {
        Rule rule = RULES.get(kind);
        Map<EolPageId, Tally> tallies = tallies(rule.side(), rule.predicates(), partners);
        Map<EolPageId, Tally> reversed = rule.contested()
                ? tallies(rule.side() == Side.SUBJECT ? Side.OBJECT : Side.SUBJECT, rule.predicates(), partners)
                : Map.of();
        List<ClueCandidate> candidates = new ArrayList<>();
        tallies.forEach((page, tally) -> {
            int records = rule.larval() ? tally.larval() : tally.records();
            if (records > 0 && reversed.getOrDefault(page, Tally.NONE).records() < tally.records()) {
                candidates.add(new ClueCandidate(kind, page, catalogued.get(page), records, tally.records(),
                        rule.larval() ? tally.firstLarval() : tally.first()));
            }
        });
        return candidates;
    }

    private static Map<EolPageId, Tally> tallies(Side side, Set<EolTermUri> predicates, List<EolPartner> partners) {
        Map<EolPageId, Tally> tallies = new LinkedHashMap<>();
        for (EolPartner partner : partners) {
            if (partner.side() == side && predicates.contains(partner.predicate())) {
                tallies.put(partner.partner(), tallies.getOrDefault(partner.partner(), Tally.NONE).plus(partner));
            }
        }
        return tallies;
    }

    /** The candidate under its name, when it has one and is the kind of organism its clue asks for. */
    private static Optional<ChosenClue> named(ClueCandidate candidate, Map<EolPageId, EolLineage> lineages) {
        boolean animalAsked = RULES.get(candidate.kind()).animal();
        CataloguedOrganism organism = candidate.organism();
        if (organism != null) {
            return (organism.group() != OrganismGroup.PLANT) == animalAsked
                    ? Optional.of(new ChosenClue(candidate, organism.label(), organism.scientificName()))
                    : Optional.empty();
        }
        // EOL has no lineage for some pages its records name: expected, and no clue
        return Optional.ofNullable(lineages.get(candidate.partner()))
                .filter(lineage -> isAnimal(lineage) == animalAsked)
                .map(lineage -> lineage.steps().getLast().canonicalName())
                .map(name -> new ChosenClue(candidate, DisplayName.of(name), ScientificName.of(name)));
    }

    private static boolean isAnimal(EolLineage lineage) {
        return lineage.steps().stream().anyMatch(step -> Objects.equals(step.pageId(), ANIMALS));
    }
}
