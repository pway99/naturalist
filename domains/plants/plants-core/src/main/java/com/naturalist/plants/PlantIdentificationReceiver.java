package com.naturalist.plants;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.Eol;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.EolRankEntityCollections.RankFactsCollection;
import com.naturalist.authority.eol.EolRankFacts;
import com.naturalist.authority.eol.EolRankSource;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.clades.CladeName;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.events.DomainEvents;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.Catalogued;
import com.naturalist.identification.FollowUpTurn;
import com.naturalist.identification.IdentificationReceiver;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.identification.PagePlacement;
import com.naturalist.identification.PlacedAnswer;
import com.naturalist.identification.ProposedAnswer;
import com.naturalist.identification.RankCitation;
import com.naturalist.identification.RankDescription;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.identification.ReceiverExtras;
import com.naturalist.identification.ReceiverExtrasSchema;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.library.CladeStep;
import com.naturalist.library.CladeView;
import com.naturalist.library.TreeOfLifeQuery;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinealRank;
import com.naturalist.taxonomy.LinnaeanFamily;
import com.naturalist.taxonomy.LinnaeanGenus;
import com.naturalist.taxonomy.LinnaeanOrder;
import com.naturalist.taxonomy.LinnaeanSpecies;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;
import com.naturalist.taxonomy.TaxonomicOrder;
import com.naturalist.taxonomy.TaxonomicSpecies;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Keeps the identifications the shared pipeline routes to plants: the answers EOL places under Archaeplastida (EOL
 * DH 3.2's accepted taxon for "Plantae"), or, when EOL cannot place, the ones the model called Plantae.
 *
 * <p>{@link #prepare} names the ranks from EOL's lineage when the answer was placed (the EOL identification design's
 * section 3, step 2), else from the model's names, and cuts at the first missing rung (C4). One batched existence read
 * per rank query decides which ranks are new (C1: a rank already catalogued is joined, never re-parented) and which
 * catalogued ranks of the chain (the identified rank included) still hold the placeholder; those are published with
 * the new ones, so a placeholder heals on the next identification to it or under it. A new
 * species needs its growth habit and life cycle: from the model's {@code plant} block, else from the species' own
 * description call; without both the catalogue is cut to the genus. Every new parent rank is saved with the placeholder
 * and published to be described in the background ({@link PlantRanksToDescribe}); the identified rank keeps the model's
 * own description. A new order is placed at the deepest clade above it on its EOL lineage, else at the
 * Plantae floor; plants places nothing below the order. Each new rank whose lineage step has an EOL page id is cited
 * to that page. {@link #commit} writes the ranks in one plants transaction. The receiver writes no citation:
 * {@code commit} returns them, for the pipeline to write once the ranks are saved.
 *
 * <p>An EOL page a naturalist named takes the other entry point, {@link #prepare(PagePlacement, Runnable)}: no model answer, the
 * names are the page's lineage down to its own rank, ranks the catalogue holds win, and the identified rank is described
 * inline from its page (for a species, with its growth habit and life cycle, or the page is refused).
 * {@link #catalogued(EolPlacement)} answers whether the catalogue already holds the page's rank.
 */
@DomainService
class PlantIdentificationReceiver implements IdentificationReceiver<PlantCatalogIdentification> {

    private static final String ANCHOR = "Archaeplastida";

    /** The model's word for the plant kingdom, which EOL DH 3.2 keeps as a synonym of Archaeplastida. */
    private static final String PLANTAE_ALIAS = "Plantae";

    private static final String EXPERT_WORD = "botanist";

    private static final String GROWTH_HABIT = "growthHabit";

    private static final String LIFE_CYCLE = "lifeCycle";

    /**
     * Where a new order is placed when its lineage meets no clade: the plant kingdom, the clade the plants console's
     * clade row falls back to ({@code PlantsController}'s Plantae/Eukaryota bridge), bookmarked on Archaeplastida.
     */
    private static final CladeName PLANTAE = CladeName.of("plantae");

    private static final PlantsDomain PLANTS_DOMAIN = new PlantsDomain();

    /** The ranks the catalogue keeps, top-down: a rung's index in a name chain. */
    private static final List<LinealRank> RUNGS =
            List.of(LinealRank.ORDER, LinealRank.FAMILY, LinealRank.GENUS, LinealRank.SPECIES);

    private static final int ORDER = 0;
    private static final int FAMILY = 1;
    private static final int GENUS = 2;
    private static final int SPECIES = 3;

    /** The plant block's properties: the species' growth habit and life cycle, each one of its enum's constants. */
    private static final String EXTRAS_SCHEMA = "{"
            + property(GROWTH_HABIT, GrowthHabit.values(),
            "How the plant holds itself up: a tree, shrub, subshrub, non-woody herb, grass-like plant or vine")
            + ", "
            + property(LIFE_CYCLE, LifeCycle.values(),
            "How many growing seasons the plant takes to complete its life: one, two, or three or more")
            + "}";

    private static final ReceiverExtras EXTRAS = new ReceiverExtras("plant", EXTRAS_SCHEMA,
            "Fill this when the subject is a plant identified to species: its growth habit and life cycle, each from "
                    + "the allowed list.");

    private static final ReceiverExtrasSchema EXTRAS_FOR_DESCRIPTIONS = new ReceiverExtrasSchema(EXTRAS_SCHEMA);

    /** The note on the citation of each new rank's EOL page. */
    private static final String PLACED_NOTE = "Placed by the Encyclopedia of Life";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final Observer observer = Observer.forClass(PlantIdentificationReceiver.class);

    private final RankDescriptionWriter rankDescriptionWriter;
    private final PlantQuery plantQuery;
    private final TreeOfLifeQuery treeOfLifeQuery;
    private final EolRankSource rankSource;
    private final PlantCatalogIdentificationTransaction transaction;
    private final DomainEvents events;

    PlantIdentificationReceiver(PlantQuery plantQuery,
                                TreeOfLifeQuery treeOfLifeQuery,
                                PlantCatalogIdentificationTransaction transaction,
                                EolRankSource rankSource,
                                DomainEvents events,
                                RankDescriptionWriter rankDescriptionWriter) {
        Objects.requireNonNull(plantQuery, "plantQuery");
        Objects.requireNonNull(treeOfLifeQuery, "treeOfLifeQuery");
        Objects.requireNonNull(transaction, "transaction");
        Objects.requireNonNull(rankSource, "rankSource");
        Objects.requireNonNull(events, "events");
        Objects.requireNonNull(rankDescriptionWriter, "rankDescriptionWriter");
        this.rankDescriptionWriter = rankDescriptionWriter;
        this.plantQuery = plantQuery;
        this.treeOfLifeQuery = treeOfLifeQuery;
        this.transaction = transaction;
        this.rankSource = rankSource;
        this.events = events;
    }

    @Override
    public DomainId domain() {
        return PLANTS_DOMAIN;
    }

    @Override
    public String anchor() {
        return ANCHOR;
    }

    @Override
    public Set<String> anchorAliases() {
        return Set.of(PLANTAE_ALIAS, ANCHOR);
    }

    @Override
    public String expertWord() {
        return EXPERT_WORD;
    }

    @Override
    public Optional<ReceiverExtras> extras() {
        return Optional.of(EXTRAS);
    }

    /** Plants has no feature reuse, so no second turn. */
    @Override
    public Optional<FollowUpTurn> followUp(PlacedAnswer answer) {
        observer.arguments("followUp", i -> i
                .valueObject(answer, "answer"))
                .throwWhenInvalid();
        return Optional.empty();
    }

    /**
     * Names, existence, descriptions, a new species' growth habit and life cycle, the new order's clade and the
     * citations, outside any transaction; the catalogue write is {@link #commit}'s, which returns the citations. One
     * that breaks its own rules is counted and left out.
     */
    @Override
    public PlantCatalogIdentification prepare(PlacedAnswer answer, @Nullable String followUpReplyJson) {
        MethodObserver methodObserver = observer.forMethod("prepare");
        methodObserver.arguments(i -> i
                .valueObject(answer, "answer"))
                .throwWhenInvalid();
        ProposedAnswer proposed = answer.proposed();
        LinealRank modelRank = Enums.named(LinealRank.class, proposed.identifiedRank());

        // 1. THE NAMES -- EOL's lineage when the answer was placed, else the model's; cut at the first missing rung
        @Nullable EolLineage lineage = placedLineage(answer.placement());
        List<Rung> rungs = lineage != null
                ? rungsOf(lineage, modelRank, methodObserver)
                : rungsOf(proposed.lineage(), modelRank, methodObserver);
        // a placed lineage with no order is outside data the catalogue cannot keep yet: refused as unplaceable, and
        // the pipeline deletes the moved photo (ruling R26)
        if (lineage != null && rungs.isEmpty()) {
            methodObserver.refused("orderPlaced").throwWhenInvalid(() -> new IdentificationRefused(
                    IdentificationRefused.Reason.UNPLACEABLE, null, null));
        }
        // the model's own names with no order, or a binomial under another genus, break the reply's rules: a fault
        methodObserver.state(s -> s
                .isTrue(!rungs.isEmpty(), "orderNamed")
                .isTrue(binomialStartsWithGenus(rungs), "binomialStartsWithGenus"))
                .throwWhenInvalid();
        Names names = Names.of(rungs);
        observePageNames(methodObserver, names, rungs.size());

        // 2. WHICH RANKS ARE NEW -- one read per rank query (C1: the deepest catalogued rank is joined as it is)
        HeldRanks held = heldRanks(names, rungs.size());
        int catalogued = held.deepest();

        // 3. THE REQUIRED GROWTH HABIT AND LIFE CYCLE -- a new species takes the model's, else its own description
        // call's; without both, the catalogue is cut to the genus
        int deepest = rungs.size() - 1;
        // the chain reached the model's rank, so its deepest rung is the one the model identified and described
        boolean modelRankReached = rungs.getLast().rank() == modelRank;
        @Nullable GrowthHabit habit = null;
        @Nullable LifeCycle cycle = null;
        if (catalogued < SPECIES && deepest >= SPECIES) {
            @Nullable JsonNode modelBlock = blockOf(proposed.extrasJson().get(EXTRAS.key()), methodObserver);
            habit = constantIn(modelBlock, GROWTH_HABIT, GrowthHabit.class, methodObserver);
            cycle = constantIn(modelBlock, LIFE_CYCLE, LifeCycle.class, methodObserver);
            // the chain reaches the species only when the model identified to it, so the species keeps the model's
            // description and its own call fills only the fields
            if (habit == null || cycle == null) {
                // the species keeps the model's description, so the facts this call read are not cited; EOL's facts
                // for its page are read for this call alone
                RankDescription species = describe(rungs.get(SPECIES), lineage, factsOf(List.of(rungs.get(SPECIES))))
                        .written();
                @Nullable JsonNode describedBlock = blockOf(species.extrasJson(), methodObserver);
                if (habit == null) {
                    habit = constantIn(describedBlock, GROWTH_HABIT, GrowthHabit.class, methodObserver);
                }
                if (cycle == null) {
                    cycle = constantIn(describedBlock, LIFE_CYCLE, LifeCycle.class, methodObserver);
                }
            }
            boolean habitNamed = habit != null;
            boolean cycleNamed = cycle != null;
            if (methodObserver.state(s -> s
                    .isTrue(habitNamed, "growthHabitNamed")
                    .isTrue(cycleNamed, "lifeCycleNamed"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                deepest = GENUS;
            }
        }

        // 4. RANKS TO DESCRIBE -- new ones saved with the placeholder, and catalogued ones still holding it;
        // commit publishes them to be described in the background.
        // A new identified rank holds the model's own description and is never described again.
        boolean modelDescribesDeepest = modelRankReached && deepest == rungs.size() - 1;
        Set<PlantRankName> toDescribe = new LinkedHashSet<PlantRankName>();
        // catalogued ranks that still hold the placeholder, the identified rank included, heal here: a catalogued rank
        // never receives the model's text, so it is queued with the new ones
        for (int i : held.placeholders()) {
            if (i <= deepest) {
                toDescribe.add(names.rankName(i));
            }
        }
        for (int i = catalogued + 1; i <= deepest; i++) {
            if (!(i == deepest && modelDescribesDeepest)) {
                toDescribe.add(names.rankName(i));
            }
        }
        PlantRankName identified = names.rankName(deepest);

        // 5. THE NEW RANKS -- the identified rank's description is the model's when it identified to that rank
        @Nullable PlantOrder newOrder = null;
        @Nullable PlantFamily newFamily = null;
        @Nullable PlantGenus newGenus = null;
        @Nullable PlantSpecies newSpecies = null;
        if (catalogued < ORDER && deepest >= ORDER) {
            newOrder = new PlantOrder(names.orderName(), names.order(),
                    descriptionOf(ORDER, deepest, modelDescribesDeepest, proposed),
                    commonNamesOf(ORDER, deepest, modelDescribesDeepest, proposed),
                    placementOf(lineage, rungs.get(ORDER), methodObserver), pageOf(rungs.get(ORDER)));
        }
        if (catalogued < FAMILY && deepest >= FAMILY) {
            newFamily = new PlantFamily(names.familyName(), names.orderName(), names.family(),
                    descriptionOf(FAMILY, deepest, modelDescribesDeepest, proposed),
                    commonNamesOf(FAMILY, deepest, modelDescribesDeepest, proposed), pageOf(rungs.get(FAMILY)));
        }
        if (catalogued < GENUS && deepest >= GENUS) {
            newGenus = new PlantGenus(names.genusName(), names.familyName(), names.family(), names.genus(),
                    descriptionOf(GENUS, deepest, modelDescribesDeepest, proposed),
                    commonNamesOf(GENUS, deepest, modelDescribesDeepest, proposed), pageOf(rungs.get(GENUS)));
        }
        if (catalogued < SPECIES && deepest >= SPECIES) {
            // no native range is asserted for a species the model identified: an empty set claims none
            newSpecies = new PlantSpecies(names.speciesName(), names.genusName(), names.species(),
                    descriptionOf(SPECIES, deepest, modelDescribesDeepest, proposed), habit, cycle,
                    Set.of(), commonNamesOf(SPECIES, deepest, modelDescribesDeepest, proposed), pageOf(rungs.get(SPECIES)));
        }

        // 6. CITATIONS -- EOL's page for each new rank whose lineage step has one, built here, best-effort, and
        // returned by commit; an invalid one is counted and left out
        List<RankCitation> citations = lineage == null ? List.of()
                : validCitations(pageCitations(rungs.subList(catalogued + 1, deepest + 1), names));

        // 7. THE CATALOGUE WRITE, PREPARED -- names and ranks only: no photo and no observation
        return new PlantCatalogIdentification(newOrder, newFamily, newGenus, newSpecies, identified, toDescribe,
                citations);
    }

    /**
     * The rank the catalogue holds for the placed taxon, by the slug of its EOL name: one read, of that rank's kind.
     * A page of a rank the catalogue does not keep is refused, counted ({@code identifiableRank}). A name
     * EOL spells that slugs to no catalogue name is refused before the read, counted ({@code pageName}).
     */
    @Override
    public Optional<EntityRef> catalogued(EolPlacement placement) {
        MethodObserver methodObserver = observer.forMethod("catalogued");
        methodObserver.arguments(i -> i
                .readModel(placement, "placement")
                .whenNotNull(placement, c -> c.isTrue(placement.isPlaced(), "pagePlaced")))
                .throwWhenInvalid();
        LinealRank rank = identifiableRank(methodObserver, placement.placed());
        List<Rung> rungs = rungsOf(placement.lineage(), rank, methodObserver);
        if (!reachesPageRank(rungs, rank) || !binomialStartsWithGenus(rungs)) {
            return Optional.empty();
        }
        PlantRankName name = identifiedName(rungs);
        // a name EOL spells in a way the catalogue cannot slug is refused here, not by the read (J4)
        methodObserver.state(s -> s
                .entityName((EntityName) name, "pageName"))
                .throwWhenInvalid();
        boolean held = switch (name) {
            case PlantSpeciesName species -> plantQuery.species().getByName(species).isPresent();
            case PlantGenusName genus -> plantQuery.genera().getByName(genus).isPresent();
            case PlantFamilyName family -> plantQuery.families().getByName(family).isPresent();
            case PlantOrderName order -> plantQuery.orders().getByName(order).isPresent();
        };
        return held ? Optional.of(new EntityRef(PLANTS_DOMAIN, (EntityName) name)) : Optional.empty();
    }

    /**
     * The catalogue write for an EOL page a naturalist named, with no model answer. The names are EOL's lineage down
     * to the page's own rank; a lineage that does not reach it is refused, counted ({@code pageRankReached}): the
     * correction never lands on a rank the naturalist did not give. Ranks the catalogue already holds win (one read
     * per rank query, as for a vision identification): only the ranks below the deepest catalogued one are created.
     * The identified rank has no common name and is described here from its page in one text-generation call, which
     * for a species also names its growth habit and life cycle; a species whose call names either not is refused,
     * counted ({@code growthHabitNamed}, {@code lifeCycleNamed}), never cut to the genus. It is never queued. New
     * parent ranks are saved with the placeholder and queued, with the catalogued parents still holding it. No EOL
     * page is cited here (there was no vision identification). The citations of the EOL facts the description states
     * travel with the prepared write and are returned by {@link #commit}; one that breaks its own rules is counted and
     * left out. The naturalist's own links are the caller's to cite.
     */
    @Override
    public PlantCatalogIdentification prepare(PagePlacement page, Runnable beforeModelCall) {
        MethodObserver methodObserver = observer.forMethod("prepare");
        methodObserver.arguments(i -> i
                .valueObject(page, "page")
                .notNull(beforeModelCall, "beforeModelCall"))
                .throwWhenInvalid();
        EolPlacement placement = page.placement();
        LinealRank pageRank = identifiableRank(methodObserver, placement.placed());
        EolLineage lineage = placement.lineage();

        // 1. THE NAMES -- EOL's lineage down to the page's rank; a gap above it refuses the page
        List<Rung> rungs = rungsOf(lineage, pageRank, methodObserver);
        boolean orderPlaced = !rungs.isEmpty();
        boolean pageRankReached = reachesPageRank(rungs, pageRank);
        methodObserver.state(s -> s
                .isTrue(orderPlaced, "orderPlaced")
                .isTrue(pageRankReached, "pageRankReached")
                .isTrue(binomialStartsWithGenus(rungs), "binomialStartsWithGenus"))
                .throwWhenInvalid();
        Names names = Names.of(rungs);
        observePageNames(methodObserver, names, rungs.size());
        int deepest = rungs.size() - 1;

        // 2. WHICH RANKS ARE NEW -- one read per rank query: ranks the catalogue holds win
        HeldRanks held = heldRanks(names, rungs.size());
        int catalogued = held.deepest();

        // 3. THE IDENTIFIED RANK, DESCRIBED INLINE -- one call, from its page's facts; for a species it also names
        // the growth habit and life cycle, and without both the page is refused
        Description description = Description.PLACEHOLDER;
        List<OnlineSource> factSources = List.of();
        @Nullable GrowthHabit habit = null;
        @Nullable LifeCycle cycle = null;
        if (catalogued < deepest) {
            Rung identifiedRung = rungs.get(deepest);
            RankFactsCollection facts = factsOf(List.of(identifiedRung));
            beforeModelCall.run();
            PlantRankDescriber.DescribedRank described = describe(identifiedRung, lineage, facts);
            description = described.written().description();
            factSources = described.citations();
            if (deepest == SPECIES) {
                @Nullable JsonNode block = blockOf(described.written().extrasJson(), methodObserver);
                habit = constantIn(block, GROWTH_HABIT, GrowthHabit.class, methodObserver);
                cycle = constantIn(block, LIFE_CYCLE, LifeCycle.class, methodObserver);
                boolean habitNamed = habit != null;
                boolean cycleNamed = cycle != null;
                methodObserver.state(s -> s
                        .isTrue(habitNamed, "growthHabitNamed")
                        .isTrue(cycleNamed, "lifeCycleNamed"))
                        .throwWhenInvalid();
            }
        }

        // 4. RANKS TO DESCRIBE -- the parents above the identified rank: new ones saved with the placeholder, and
        // catalogued ones still holding it; never the identified rank
        Set<PlantRankName> toDescribe = new LinkedHashSet<PlantRankName>();
        for (int i : held.placeholders()) {
            if (i < deepest) {
                toDescribe.add(names.rankName(i));
            }
        }
        for (int i = catalogued + 1; i < deepest; i++) {
            toDescribe.add(names.rankName(i));
        }

        // 5. THE NEW RANKS -- no common names; the parents hold the placeholder, the identified rank its description
        @Nullable PlantOrder newOrder = null;
        @Nullable PlantFamily newFamily = null;
        @Nullable PlantGenus newGenus = null;
        @Nullable PlantSpecies newSpecies = null;
        if (catalogued < ORDER) {
            newOrder = new PlantOrder(names.orderName(), names.order(), pageDescriptionOf(ORDER, deepest, description),
                    Set.of(), placementOf(lineage, rungs.get(ORDER), methodObserver), pageOf(rungs.get(ORDER)));
        }
        if (catalogued < FAMILY && deepest >= FAMILY) {
            newFamily = new PlantFamily(names.familyName(), names.orderName(), names.family(),
                    pageDescriptionOf(FAMILY, deepest, description), Set.of(), pageOf(rungs.get(FAMILY)));
        }
        if (catalogued < GENUS && deepest >= GENUS) {
            newGenus = new PlantGenus(names.genusName(), names.familyName(), names.family(), names.genus(),
                    pageDescriptionOf(GENUS, deepest, description), Set.of(), pageOf(rungs.get(GENUS)));
        }
        if (catalogued < SPECIES && deepest >= SPECIES) {
            // no native range is asserted: an empty set claims none
            newSpecies = new PlantSpecies(names.speciesName(), names.genusName(), names.species(), description, habit,
                    cycle, Set.of(), Set.of(), pageOf(rungs.get(SPECIES)));
        }

        // 6. CITATIONS -- of the facts the description states, returned by commit; an invalid one is counted and left
        // out
        PlantRankName identified = identifiedName(rungs);
        EntityRef identifiedRef = new EntityRef(PLANTS_DOMAIN, (EntityName) identified);
        List<RankCitation> citations = validCitations(factSources.stream()
                .map(fact -> new RankCitation(identifiedRef, fact, PlantRankDescriber.FACT_NOTE))
                .toList());

        // 7. THE CATALOGUE WRITE, PREPARED -- names and ranks only: no photo and no observation
        return new PlantCatalogIdentification(newOrder, newFamily, newGenus, newSpecies, identified, toDescribe,
                citations);
    }

    /**
     * Writes the prepared catalogue in one plants transaction, then publishes the ranks to describe. Returns the
     * identified rank and the prepared citations, which the caller writes now that the ranks are saved.
     */
    @Override
    public Catalogued commit(PlantCatalogIdentification prepared) {
        observer.arguments("commit", i -> i
                .aggregate(prepared, "prepared"))
                .throwWhenInvalid();
        transaction.execute(prepared);
        // after the commit: a worker that reads the ranks finds them
        if (!prepared.toDescribe().isEmpty()) {
            events.publish(PlantRanksToDescribe.of(prepared.toDescribe()));
        }
        return new Catalogued(new EntityRef(PLANTS_DOMAIN, (EntityName) prepared.identified()),
                prepared.citations());
    }

    // ----- an EOL page's names -----

    /**
     * The page's rank as the catalogue keeps it (order, family, genus or species); any other rank, or none, is
     * refused, counted.
     */
    private static LinealRank identifiableRank(MethodObserver methodObserver, EolTaxon placed) {
        @Nullable LinealRank rank = placed.rank() == null ? null : rungRank(NamedValues.value(placed.rank()));
        methodObserver.state(s -> s
                .isTrue(rank != null, "identifiableRank"))
                .throwWhenInvalid();
        return rank;
    }

    /** The page's description for the identified rank; the placeholder for a parent above it. */
    private static Description pageDescriptionOf(int rung, int deepest, Description identified) {
        return rung == deepest ? identified : Description.PLACEHOLDER;
    }

    // ----- the names -----

    /** The EOL page of the rung's lineage step: null for a name the model gave, or a step with no page. */
    private static @Nullable EolPageId pageOf(Rung rung) {
        return rung.step() == null ? null : rung.step().pageId();
    }

    /** One name of the chain: its rank, the name as its source spells it, and its lineage step (EOL names only). */
    private record Rung(LinealRank rank, String name, EolLineage.@Nullable Step step, int stepIndex) {
    }

    /** The placement's lineage when EOL placed the answer; null when it was not checked or placed nothing. */
    private static @Nullable EolLineage placedLineage(@Nullable EolPlacement placement) {
        return placement == null || !placement.isPlaced() ? null : placement.lineage();
    }

    /**
     * The lineage's order, family, genus and species, top-down, down to the model's rank or the first rung the
     * lineage lacks (C4), whichever comes first: the model's name never fills the gap.
     */
    private static List<Rung> rungsOf(EolLineage lineage, LinealRank modelRank, MethodObserver methodObserver) {
        Map<LinealRank, Rung> byRank = new HashMap<LinealRank, Rung>();
        List<EolLineage.Step> steps = lineage.steps();
        for (int i = 0; i < steps.size(); i++) {
            EolLineage.Step step = steps.get(i);
            LinealRank rank = step.rank() == null ? null : rungRank(NamedValues.value(step.rank()));
            if (rank != null) {
                byRank.putIfAbsent(rank, new Rung(rank, step.canonicalName(), step, i));
            }
        }
        // EOL's lineage lacking a rung is outside data, fine as it is (R29)
        return cut(byRank, modelRank, Level.INFO, methodObserver);
    }

    /** The model's own order, family, genus and binomial, down to its rank or the first it left out (C4). */
    private static List<Rung> rungsOf(EolProposedLineage proposed, LinealRank modelRank,
                                      MethodObserver methodObserver) {
        Map<LinealRank, Rung> byRank = new HashMap<LinealRank, Rung>();
        putIfNamed(byRank, LinealRank.ORDER, proposed.order());
        putIfNamed(byRank, LinealRank.FAMILY, proposed.family());
        putIfNamed(byRank, LinealRank.GENUS, proposed.genus());
        putIfNamed(byRank, LinealRank.SPECIES, proposed.species());
        // the model leaving out a rung it identified below is its own reply's gap (R29)
        return cut(byRank, modelRank, Level.WARN, methodObserver);
    }

    private static void putIfNamed(Map<LinealRank, Rung> byRank, LinealRank rank, @Nullable String name) {
        if (StringUtils.isNotBlank(name)) {
            byRank.put(rank, new Rung(rank, name.strip(), null, -1));
        }
    }

    /**
     * The unbroken chain from the order down to {@code modelRank}. A chain cut short of it (a gap, or a lineage that
     * stops early) is counted at {@code level} under the first missing rung, e.g. {@code rungNamed.family} (C4's
     * finding): INFO for EOL's lineage, WARN for the model's names. An empty chain is not counted here: the caller
     * refuses it.
     */
    private static List<Rung> cut(Map<LinealRank, Rung> byRank, LinealRank modelRank, Level level,
                                  MethodObserver methodObserver) {
        int target = RUNGS.indexOf(modelRank);
        List<Rung> chain = new ArrayList<Rung>();
        for (int i = 0; i <= target && byRank.containsKey(RUNGS.get(i)); i++) {
            chain.add(byRank.get(RUNGS.get(i)));
        }
        if (!chain.isEmpty() && chain.size() <= target) {
            methodObserver.refused("rungNamed." + RUNGS.get(chain.size()).name().toLowerCase(Locale.ROOT))
                    .observe(level);
        }
        return List.copyOf(chain);
    }

    /**
     * The catalogue rank an EOL rank spells ({@code "family"}); null for one it does not keep ({@code "superorder"}).
     */
    private static @Nullable LinealRank rungRank(String eolRank) {
        LinealRank rank = Enums.named(LinealRank.class, eolRank.strip().toUpperCase(Locale.ROOT));
        return rank != null && RUNGS.contains(rank) ? rank : null;
    }

    /** Whether the binomial opens with its genus; vacuously true without both. */
    private static boolean binomialStartsWithGenus(List<Rung> rungs) {
        if (rungs.size() <= SPECIES) {
            return true;
        }
        String binomial = rungs.get(SPECIES).name();
        int space = binomial.indexOf(' ');
        return space > 0 && binomial.substring(0, space).equalsIgnoreCase(rungs.get(GENUS).name());
    }

    /** Whether the chain reaches the page's own rank: a lineage with a gap above it, or none, does not. */
    private static boolean reachesPageRank(List<Rung> rungs, LinealRank pageRank) {
        return !rungs.isEmpty() && rungs.getLast().rank() == pageRank;
    }

    /**
     * The catalogue's name of the chain's deepest rung, the rank a page identifies: the one derivation
     * {@link #catalogued} looks a page's rank up by and {@link #prepare(PagePlacement, Runnable)} creates it under, so
     * a rank a page created is found again.
     */
    private static PlantRankName identifiedName(List<Rung> rungs) {
        return Names.of(rungs).rankName(rungs.size() - 1);
    }

    /**
     * Refuses, counted ({@code pageName}), a chain whose catalogue names are not names the catalogue can hold, before
     * any read or write takes them: a name EOL spells with a hybrid sign or an accented letter slugs to one that no
     * read could take (J4: a name built from an authority's canonical name is observed before it is read).
     */
    private static void observePageNames(MethodObserver methodObserver, Names names, int depth) {
        List<EntityName> built = new ArrayList<EntityName>();
        for (int i = 0; i < depth; i++) {
            built.add((EntityName) names.rankName(i));
        }
        methodObserver.state(s -> built.forEach(name -> s.entityName(name, "pageName")))
                .throwWhenInvalid();
    }

    /** The last word of a binomial ({@code "Quercus agrifolia"} gives {@code "agrifolia"}). */
    private static String epithetOf(String binomial) {
        return binomial.substring(binomial.lastIndexOf(' ') + 1);
    }

    /**
     * The chain's taxonomic names and their catalogue slugs, each slug derived by the taxonomy kernel's Linnaean
     * contracts, so it is the slug the rank records' own name rules expect. A rank below the chain is null.
     */
    private record Names(TaxonomicOrder order, @Nullable TaxonomicFamily family, @Nullable TaxonomicGenus genus,
                         @Nullable TaxonomicSpecies species)
            implements LinnaeanOrder, LinnaeanFamily<PlantOrderName>, LinnaeanGenus<PlantFamilyName>,
            LinnaeanSpecies<PlantGenusName> {

        static Names of(List<Rung> rungs) {
            return new Names(
                    TaxonomicOrder.of(rungs.get(ORDER).name()),
                    rungs.size() > FAMILY ? TaxonomicFamily.of(rungs.get(FAMILY).name()) : null,
                    rungs.size() > GENUS ? TaxonomicGenus.of(rungs.get(GENUS).name()) : null,
                    rungs.size() > SPECIES ? TaxonomicSpecies.of(epithetOf(rungs.get(SPECIES).name())) : null);
        }

        @Override
        public PlantOrderName orderName() {
            return PlantOrderName.of(orderSlug());
        }

        @Override
        public PlantFamilyName familyName() {
            return PlantFamilyName.of(familySlug());
        }

        @Override
        public PlantGenusName genusName() {
            return PlantGenusName.of(genusSlug());
        }

        PlantSpeciesName speciesName() {
            return PlantSpeciesName.of(binomialSlug());
        }

        PlantRankName rankName(int rung) {
            return switch (rung) {
                case ORDER -> orderName();
                case FAMILY -> familyName();
                case GENUS -> genusName();
                default -> speciesName();
            };
        }
    }

    // ----- what the catalogue holds -----

    /**
     * What the catalogue holds of a name chain: the index of the deepest rung already catalogued (-1 when none is), and
     * the catalogued order, family and genus rungs that still hold the placeholder.
     */
    private record HeldRanks(int deepest, Set<Integer> placeholders) {
    }

    /**
     * What the catalogue holds of the chain: one read per rank query, whatever the chain's length. A stored rank that
     * breaks its own rules is counted at WARN and not taken for a placeholder.
     */
    private HeldRanks heldRanks(Names names, int depth) {
        MethodObserver methodObserver = observer.forMethod("heldRanks");
        methodObserver.arguments(i -> i
                .notNull(names, "names")
                .inRange(depth, 1, RUNGS.size(), "depth"))
                .throwWhenInvalid();
        Set<Integer> placeholders = new LinkedHashSet<Integer>();
        boolean species = depth > SPECIES
                && !plantQuery.species().findByNameSet(Set.of(names.speciesName())).isEmpty();
        List<PlantGenus> genera = depth > GENUS
                ? plantQuery.genera().findByNameSet(Set.of(names.genusName())).stream().toList() : List.of();
        if (genera.stream()
                .filter(methodObserver.validState(Level.WARN, (c, row) -> c.namedEntity(row, "storedGenus")))
                .anyMatch(row -> row.description().isPlaceholderText())) {
            placeholders.add(GENUS);
        }
        List<PlantFamily> families = depth > FAMILY
                ? plantQuery.families().findByNameSet(Set.of(names.familyName())).stream().toList() : List.of();
        if (families.stream()
                .filter(methodObserver.validState(Level.WARN, (c, row) -> c.namedEntity(row, "storedFamily")))
                .anyMatch(row -> row.description().isPlaceholderText())) {
            placeholders.add(FAMILY);
        }
        List<PlantOrder> orders = plantQuery.orders().findByNameSet(Set.of(names.orderName())).stream().toList();
        if (orders.stream()
                .filter(methodObserver.validState(Level.WARN, (c, row) -> c.namedEntity(row, "storedOrder")))
                .anyMatch(row -> row.description().isPlaceholderText())) {
            placeholders.add(ORDER);
        }
        boolean genus = !genera.isEmpty();
        boolean family = !families.isEmpty();
        boolean order = !orders.isEmpty();
        return new HeldRanks(species ? SPECIES : genus ? GENUS : family ? FAMILY : order ? ORDER : -1, placeholders);
    }

    // ----- descriptions, the growth habit and the life cycle -----

    /**
     * Writes the rung's description from EOL's facts for its page when {@code facts} has them, else from its lineage,
     * with the citations of the facts it states: none when it was written from the lineage or fell back to the
     * placeholder.
     */
    private PlantRankDescriber.DescribedRank describe(Rung rung, @Nullable EolLineage lineage,
                                                      RankFactsCollection facts) {
        @Nullable EolPageId pageId = rung.step() == null ? null : rung.step().pageId();
        @Nullable EolRankFacts read = pageId == null ? null : facts.forPage(pageId).orElse(null);
        // facts that fail their own rules are not stated: the rung is described from its lineage and cites nothing
        @Nullable EolRankFacts found = read != null && observer.state("describe", s -> s.valueObjectOrNull(read, "facts"))
                .observe(Level.WARN)
                .isNotValid() ? null : read;
        String source = found == null ? lineageSummary(lineage, rung) : found.text();
        RankDescription written = rankDescriptionWriter.describe(rung.name(), EXPERT_WORD, source,
                EXTRAS_FOR_DESCRIPTIONS);
        return new PlantRankDescriber.DescribedRank(written,
                found == null || Boolean.TRUE.equals(written.fallback()) ? List.of() : found.citations(), pageId);
    }

    /**
     * What EOL says of the page of each rung, read together: one call, however many rungs. A rung with no page, or
     * one EOL cannot answer for, is absent. A failing source is noticed and answers none: the rungs are described
     * from their lineage and identification goes on.
     */
    private RankFactsCollection factsOf(List<Rung> rungs) {
        Set<EolPageId> pageIds = new LinkedHashSet<EolPageId>();
        for (Rung rung : rungs) {
            if (rung.step() != null && rung.step().pageId() != null) {
                pageIds.add(rung.step().pageId());
            }
        }
        if (pageIds.isEmpty()) {
            return RankFactsCollection.empty();
        }
        try {
            return rankSource.factsFor(pageIds);
        } catch (Exception e) {
            // degraded: the rungs are described from their lineage instead and identification goes on
            observer.noticeError("factsOf", "factsLookup", e, Handling.SWALLOWED);
            return RankFactsCollection.empty();
        }
    }

    /**
     * The rank's EOL lineage as the description's source text, root first, each step with its rank where EOL gives
     * one; null for a name that is not EOL's.
     */
    private static @Nullable String lineageSummary(@Nullable EolLineage lineage, Rung rung) {
        if (lineage == null || rung.stepIndex() < 0) {
            return null;
        }
        return "Lineage in the Encyclopedia of Life, root first: " + lineage.steps().subList(0, rung.stepIndex() + 1)
                .stream()
                .map(step -> step.rank() == null
                        ? step.canonicalName() : step.canonicalName() + " (" + NamedValues.value(step.rank()) + ")")
                .collect(Collectors.joining(" > "));
    }

    /** A block of extras read as JSON; null when there is none, or (noticed) one that is not JSON. */
    private static @Nullable JsonNode blockOf(@Nullable String extrasJson, MethodObserver methodObserver) {
        if (extrasJson == null) {
            return null;
        }
        try {
            return MAPPER.readTree(extrasJson);
        } catch (Exception e) {
            // a block that is not JSON names no field; the description call or the cut to the genus follows
            methodObserver.noticeError("extrasParse", e, Handling.SWALLOWED);
            return null;
        }
    }

    /**
     * The constant of {@code type} a block names under {@code property}; null when it names none, or (counted at
     * WARN under the property's name) a value that is none of the enum's constants.
     */
    private static <E extends Enum<E>> @Nullable E constantIn(@Nullable JsonNode block, String property, Class<E> type,
                                                              MethodObserver methodObserver) {
        JsonNode value = block == null ? null : block.get(property);
        if (value == null || value.isNull()) {
            return null;
        }
        // a value that is no constant of the enum is the model's to fix: counted, and treated as none named
        String named = value.isTextual() ? value.asText() : value.toString();
        if (methodObserver.state(s -> s
                .enumValue(named, type, property))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return Enums.named(type, named);
    }

    /**
     * The model's description for the rank it identified to and described; the placeholder for every other, which the
     * background description replaces.
     */
    private static Description descriptionOf(int rung, int deepest, boolean modelDescribesDeepest,
                                             ProposedAnswer proposed) {
        return rung == deepest && modelDescribesDeepest ? proposed.description()
                : Description.PLACEHOLDER;
    }

    private static Set<CommonName> commonNamesOf(int rung, int deepest, boolean modelDescribesDeepest,
                                                 ProposedAnswer proposed) {
        return rung == deepest && modelDescribesDeepest && StringUtils.isNotBlank(proposed.commonName())
                ? Set.of(CommonName.of(proposed.commonName())) : Set.of();
    }

    // ----- the new order's clade -----

    /**
     * The deepest clade above the order on its EOL lineage, as the tree of life lays its clades over that lineage (a
     * read of the tree's snapshot, no select); never a clade at the order's own node. Otherwise the Plantae floor:
     * with no EOL lineage for the order, counted at INFO as {@code lineagePlaced} (outside data, R29); with a view
     * that breaks its rules, or clades that stop above Plantae, counted at WARN (the tree should have answered).
     */
    private CladeName placementOf(@Nullable EolLineage lineage, Rung order, MethodObserver methodObserver) {
        if (lineage == null || order.stepIndex() < 0) {
            methodObserver.refused("lineagePlaced").observe(Level.INFO);
            return PLANTAE;
        }
        CladeView view = treeOfLifeQuery.outlineOf(new EolLineage(lineage.steps().subList(0, order.stepIndex() + 1)));
        if (methodObserver.state(s -> s
                .readModel(view, "view"))
                .observe(Level.WARN)
                .isNotValid()) {
            return PLANTAE;
        }
        List<CladeName> clades = view.cladeAncestry().stream()
                .map(CladeStep::name)
                .filter(Objects::nonNull)
                .toList();
        if (methodObserver.state(s -> s
                .isTrue(clades.contains(PLANTAE), "plantaeOnLineage"))
                .observe(Level.WARN)
                .isNotValid()) {
            return PLANTAE;
        }
        return clades.getLast();
    }

    // ----- citations -----

    /**
     * EOL's page {@code pageId} as the citation of the rank {@code rankName}, named {@code eol-<rank slug>-<page id>}:
     * the one scheme both the identification path and {@link #pageCitation} use, so they never drift.
     */
    private static OnlineSource eolPageCitation(EntityName rankName, EolPageId pageId, String canonicalName) {
        return Eol.citation(
                CitationName.of("eol-" + NamedValues.value(rankName) + "-" + NamedValues.value(pageId)),
                pageId, canonicalName + " -- " + Eol.SOURCE.displayName(), null, null, null);
    }

    @Override
    public OnlineSource pageCitation(EntityRef landed, EolPlacement placement) {
        observer.arguments("pageCitation", i -> i
                .valueObject(landed, "landed")
                .whenNotNull(landed, c -> c.isTrue(PLANTS_DOMAIN.equals(landed.domain()), "landedHere"))
                .readModel(placement, "placement")
                .whenNotNull(placement, c -> c
                        .isTrue(placement.isPlaced(), "pagePlaced")
                        .whenNotNull(placement.placed(), d -> d.namedValue(placement.placed().pageId(), "pageId"))))
                .throwWhenInvalid();
        EolTaxon placed = placement.placed();
        return eolPageCitation(landed.name(), placed.pageId(), placed.canonicalName());
    }

    /**
     * EOL's page as a citation of each new rank, top-down. A step without a page id is skipped and counted at INFO
     * (outside data that is fine as it is). Best-effort: one that cannot be built is noticed and left out, and a missing
     * argument is counted at WARN and nothing is cited.
     */
    private static List<RankCitation> pageCitations(List<Rung> newRungs, Names names) {
        MethodObserver methodObserver = observer.forMethod("pageCitations");
        if (methodObserver.arguments(i -> i
                .notNull(newRungs, "newRungs")
                .noNullElements(newRungs, "newRungs")
                .notNull(names, "names"))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of();
        }
        List<RankCitation> citations = new ArrayList<RankCitation>();
        for (Rung rung : newRungs) {
            EolPageId pageId = rung.step() == null ? null : rung.step().pageId();
            if (pageId == null) {
                methodObserver.refused("noPageId").observe(Level.INFO);
                continue;
            }
            EntityName rankName = (EntityName) names.rankName(RUNGS.indexOf(rung.rank()));
            try {
                citations.add(new RankCitation(new EntityRef(PLANTS_DOMAIN, rankName),
                        eolPageCitation(rankName, pageId, rung.name()), PLACED_NOTE));
            } catch (Exception e) {
                // degraded: the identification goes on without this citation
                methodObserver.noticeError("citationBuild", e, Handling.SWALLOWED);
            }
        }
        return citations;
    }

    /**
     * {@code citations} without those that break their own rules, each counted at WARN: the aggregate checks its
     * citations, so one bad citation left in would refuse the whole write.
     */
    private static List<RankCitation> validCitations(List<RankCitation> citations) {
        MethodObserver methodObserver = observer.forMethod("validCitations");
        if (methodObserver.arguments(i -> i
                .notNull(citations, "citations"))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of();
        }
        return citations.stream()
                .filter(methodObserver.validArguments(Level.WARN, (i, c) -> i.valueObject(c, "citation")))
                .toList();
    }

    /** One property of the plant block's schema: a string from {@code constants}, with its description. */
    private static String property(String name, Enum<?>[] constants, String description) {
        return "\"" + name + "\": {\"type\": \"string\", \"enum\": ["
                + Arrays.stream(constants)
                .map(constant -> "\"" + constant.name() + "\"")
                .collect(Collectors.joining(", "))
                + "], \"description\": \"" + description + "\"}";
    }
}
