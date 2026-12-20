package com.naturalist.arachnids;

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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Keeps the identifications the shared pipeline routes to arachnids: the answers EOL places under Arachnida (or, when
 * EOL cannot place, the ones the model called Arachnida). The spider the model took for an insect lands here, so the
 * routing line always shows (ruling R15).
 *
 * <p>{@link #prepare} names the ranks from EOL's lineage when the answer was placed (the EOL identification design's
 * section 3, step 2), else from the model's names, and cuts at the first missing rung (C4). One batched existence read
 * per rank query decides which ranks are new (C1: a rank already catalogued is joined, never re-parented) and which
 * catalogued ranks of the chain (the identified rank included) still hold the placeholder; those are published with
 * the new ones, so a placeholder heals on the next identification to it or under it. A new
 * family's required hunting strategy comes from the model's {@code arachnid} block, else from one inline description
 * call (the family keeps that description); with no valid strategy the catalogue is cut to the order. Every other new
 * parent rank is saved with the placeholder and published to be described in the background
 * ({@link ArachnidRanksToDescribe}); the identified rank keeps the model's own description. A new
 * order is placed at the deepest clade on its EOL lineage, else at the Arachnida floor. Each new rank whose lineage
 * step has an EOL page id is cited to that page. {@link #commit} writes the ranks in one arachnids transaction. The
 * receiver writes no citation: {@code commit} returns them, for the pipeline to write once the ranks are saved.
 *
 * <p>An EOL page a naturalist named takes the other entry point, {@link #prepare(PagePlacement, Runnable)}: no model answer, the
 * names are the page's lineage down to its own rank, ranks the catalogue holds win, and the identified rank is described
 * inline from its page (a new family with its hunting strategy, or the page is refused).
 * {@link #catalogued(EolPlacement)} answers whether the catalogue already holds the page's rank.
 */
@DomainService
class ArachnidIdentificationReceiver implements IdentificationReceiver<ArachnidCatalogIdentification> {

    private static final String ANCHOR = "Arachnida";

    /** The note on the citation of each new rank's EOL page. */
    private static final String PLACED_NOTE = "Placed by the Encyclopedia of Life";

    private static final String EXPERT_WORD = "arachnologist";

    private static final String HUNTING_STRATEGY = "huntingStrategy";

    /** Where a new order is placed when its lineage meets no clade: every arachnid is in Arachnida. */
    private static final CladeName ARACHNIDA = CladeName.of("arachnida");

    /** The spiders: the one order whose families carry a hunting strategy. */
    private static final ArachnidOrderName ARANEAE = ArachnidOrderName.of("araneae");

    private static final ArachnidsDomain ARACHNIDS_DOMAIN = new ArachnidsDomain();

    /** The ranks the catalogue keeps, top-down: a rung's index in a name chain. */
    private static final List<LinealRank> RUNGS =
            List.of(LinealRank.ORDER, LinealRank.FAMILY, LinealRank.GENUS, LinealRank.SPECIES);

    private static final int ORDER = 0;
    private static final int FAMILY = 1;
    private static final int GENUS = 2;
    private static final int SPECIES = 3;

    /** The arachnid block's properties: the family's hunting strategy, one of the enum's constants. */
    private static final String EXTRAS_SCHEMA = "{\"" + HUNTING_STRATEGY + "\": {\"type\": \"string\", \"enum\": ["
            + Arrays.stream(HuntingStrategy.values())
            .map(strategy -> "\"" + strategy.name() + "\"")
            .collect(Collectors.joining(", "))
            + "], \"description\": \"How the spider's family catches its prey: chasing it, waiting in ambush, "
            + "building a web, or ambushing from a burrow\"}}";

    private static final ReceiverExtras EXTRAS = new ReceiverExtras("arachnid", EXTRAS_SCHEMA,
            "Fill this when the subject is a spider: how its family catches prey, from the allowed list. Leave it "
                    + "out for harvestmen, mites and other arachnids that are not spiders.");

    private static final ReceiverExtrasSchema EXTRAS_FOR_DESCRIPTIONS = new ReceiverExtrasSchema(EXTRAS_SCHEMA);

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final Observer observer = Observer.forClass(ArachnidIdentificationReceiver.class);

    private final RankDescriptionWriter rankDescriptionWriter;
    private final ArachnidQuery arachnidQuery;
    private final TreeOfLifeQuery treeOfLifeQuery;
    private final EolRankSource rankSource;
    private final ArachnidCatalogIdentificationTransaction transaction;
    private final DomainEvents events;
    // Describes inline the rank an EOL page names, and a new family above it.
    private final ArachnidRankDescriber describer;

    ArachnidIdentificationReceiver(ArachnidQuery arachnidQuery,
                                   TreeOfLifeQuery treeOfLifeQuery,
                                   ArachnidCatalogIdentificationTransaction transaction,
                                   EolRankSource rankSource,
                                   DomainEvents events,
                                   ArachnidRankDescriber describer,
                                   RankDescriptionWriter rankDescriptionWriter) {
        Objects.requireNonNull(arachnidQuery, "arachnidQuery");
        Objects.requireNonNull(treeOfLifeQuery, "treeOfLifeQuery");
        Objects.requireNonNull(transaction, "transaction");
        Objects.requireNonNull(rankSource, "rankSource");
        Objects.requireNonNull(events, "events");
        Objects.requireNonNull(describer, "describer");
        Objects.requireNonNull(rankDescriptionWriter, "rankDescriptionWriter");
        this.rankDescriptionWriter = rankDescriptionWriter;
        this.arachnidQuery = arachnidQuery;
        this.treeOfLifeQuery = treeOfLifeQuery;
        this.transaction = transaction;
        this.rankSource = rankSource;
        this.events = events;
        this.describer = describer;
    }

    @Override
    public DomainId domain() {
        return ARACHNIDS_DOMAIN;
    }

    @Override
    public String anchor() {
        return ANCHOR;
    }

    @Override
    public Set<String> anchorAliases() {
        return Set.of(ANCHOR);
    }

    /** A spider taken for an insect is the common confusion, so the routing line always shows (ruling R15). */
    @Override
    public boolean alwaysExplainRouting() {
        return true;
    }

    @Override
    public String expertWord() {
        return EXPERT_WORD;
    }

    @Override
    public Optional<ReceiverExtras> extras() {
        return Optional.of(EXTRAS);
    }

    /** Arachnids has no feature reuse, so no second turn. */
    @Override
    public Optional<FollowUpTurn> followUp(PlacedAnswer answer) {
        observer.arguments("followUp", i -> i
                .valueObject(answer, "answer"))
                .throwWhenInvalid();
        return Optional.empty();
    }

    /**
     * Names, existence, descriptions, the required hunting strategy, the new order's clade and the citations, outside
     * any transaction; the catalogue write is {@link #commit}'s, which returns the citations. One that breaks its own
     * rules is counted and left out.
     */
    @Override
    public ArachnidCatalogIdentification prepare(PlacedAnswer answer, @Nullable String followUpReplyJson) {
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
        // a placed lineage with no order (a mite under Acari) is outside data the catalogue cannot keep yet: refused as
        // unplaceable, and the pipeline deletes the moved photo (ruling R26)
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

        // 3. THE REQUIRED HUNTING STRATEGY -- a new family takes the model's, else its description call's; with
        // neither, the catalogue is cut to the order. The call runs only when the model gave none, and the family it
        // describes keeps that description (it is real text, never queued).
        Map<Integer, RankDescription> written = new HashMap<Integer, RankDescription>();
        // the citations of the EOL facts the inline family description states
        Map<LinealRank, List<OnlineSource>> cited = new HashMap<LinealRank, List<OnlineSource>>();
        int deepest = rungs.size() - 1;
        // the chain reached the model's rank, so its deepest rung is the one the model identified and described
        boolean modelRankReached = rungs.getLast().rank() == modelRank;
        @Nullable HuntingStrategy strategy = null;
        if (catalogued < FAMILY && deepest >= FAMILY) {
            strategy = strategyIn(proposed.extrasJson().get(EXTRAS.key()), methodObserver);
            boolean familyByModel = modelRankReached && deepest == FAMILY;
            if (strategy == null) {
                // EOL's facts for the family's page, read for this call alone
                Described described = describe(rungs.get(FAMILY), lineage, factsOf(List.of(rungs.get(FAMILY))));
                RankDescription family = described.written();
                // the identified family keeps the model's description, so the facts this call read are not cited
                if (!familyByModel && !Boolean.TRUE.equals(family.fallback())) {
                    written.put(FAMILY, family);
                    cited.put(rungs.get(FAMILY).rank(), described.citations());
                }
                strategy = strategyIn(family.extrasJson(), methodObserver);
            }
            if (strategy == null) {
                // only spiders carry a hunting strategy: none for a harvestman, mite or scorpion is the right reply
                methodObserver.refused("huntingStrategyNamed")
                        .observe(ARANEAE.equals(names.orderName()) ? Level.WARN : Level.INFO);
                deepest = ORDER;
            }
        }

        // 4. RANKS TO DESCRIBE -- new ones saved with the placeholder, and catalogued ones still holding it;
        // commit publishes them to be described in the background.
        // A new identified rank holds the model's own description and a family the inline call described holds real
        // text: neither is queued.
        boolean modelDescribesDeepest = modelRankReached && deepest == rungs.size() - 1;
        Set<ArachnidRankName> toDescribe = new LinkedHashSet<ArachnidRankName>();
        // catalogued ranks that still hold the placeholder, the identified rank included, heal here: a catalogued rank
        // never receives the model's text, so it is queued with the new ones
        for (int i : held.placeholders()) {
            if (i <= deepest) {
                toDescribe.add(names.rankName(i));
            }
        }
        for (int i = catalogued + 1; i <= deepest; i++) {
            if (!written.containsKey(i) && !(i == deepest && modelDescribesDeepest)) {
                toDescribe.add(names.rankName(i));
            }
        }
        ArachnidRankName identified = names.rankName(deepest);

        // 5. THE NEW RANKS -- the identified rank's description is the model's when it identified to that rank
        @Nullable ArachnidOrder newOrder = null;
        @Nullable ArachnidFamily newFamily = null;
        @Nullable ArachnidGenus newGenus = null;
        @Nullable ArachnidSpecies newSpecies = null;
        if (catalogued < ORDER && deepest >= ORDER) {
            newOrder = new ArachnidOrder(names.orderName(), names.order(),
                    descriptionOf(ORDER, deepest, modelDescribesDeepest, proposed, written),
                    commonNamesOf(ORDER, deepest, modelDescribesDeepest, proposed),
                    placementOf(lineage, rungs.get(ORDER), methodObserver), pageOf(rungs.get(ORDER)));
        }
        if (catalogued < FAMILY && deepest >= FAMILY) {
            newFamily = new ArachnidFamily(names.familyName(), names.orderName(), names.family(),
                    descriptionOf(FAMILY, deepest, modelDescribesDeepest, proposed, written),
                    commonNamesOf(FAMILY, deepest, modelDescribesDeepest, proposed), strategy,
                    sightingNotesOf(FAMILY, deepest, modelDescribesDeepest, proposed), pageOf(rungs.get(FAMILY)));
        }
        if (catalogued < GENUS && deepest >= GENUS) {
            newGenus = new ArachnidGenus(names.genusName(), names.familyName(), names.family(), names.genus(),
                    descriptionOf(GENUS, deepest, modelDescribesDeepest, proposed, written),
                    commonNamesOf(GENUS, deepest, modelDescribesDeepest, proposed), pageOf(rungs.get(GENUS)));
        }
        if (catalogued < SPECIES && deepest >= SPECIES) {
            newSpecies = new ArachnidSpecies(names.speciesName(), names.genusName(), names.species(),
                    descriptionOf(SPECIES, deepest, modelDescribesDeepest, proposed, written),
                    commonNamesOf(SPECIES, deepest, modelDescribesDeepest, proposed), null,
                    sightingNotesOf(SPECIES, deepest, modelDescribesDeepest, proposed), pageOf(rungs.get(SPECIES)));
        }

        // 6. CITATIONS -- EOL's page for each new rank whose lineage step has one, then the facts its description
        // states, built here, best-effort, and returned by commit; an invalid one is counted and left out
        List<RankCitation> citations = lineage == null ? List.of()
                : validCitations(
                rankCitations(rungs.subList(catalogued + 1, deepest + 1), names, cited));

        // 7. THE CATALOGUE WRITE, PREPARED -- names and ranks only: no photo and no observation
        return new ArachnidCatalogIdentification(newOrder, newFamily, newGenus, newSpecies, identified, toDescribe,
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
        ArachnidRankName name = identifiedName(rungs);
        // a name EOL spells in a way the catalogue cannot slug is refused here, not by the read (J4)
        methodObserver.state(s -> s
                .entityName((EntityName) name, "pageName"))
                .throwWhenInvalid();
        boolean held = switch (name) {
            case ArachnidSpeciesName species -> arachnidQuery.species().getByName(species).isPresent();
            case ArachnidGenusName genus -> arachnidQuery.genera().getByName(genus).isPresent();
            case ArachnidFamilyName family -> arachnidQuery.families().getByName(family).isPresent();
            case ArachnidOrderName order -> arachnidQuery.orders().getByName(order).isPresent();
        };
        return held ? Optional.of(new EntityRef(ARACHNIDS_DOMAIN, (EntityName) name)) : Optional.empty();
    }

    /**
     * The catalogue write for an EOL page a naturalist named, with no model answer. The names are EOL's lineage down
     * to the page's own rank; a lineage that does not reach it is refused, counted ({@code pageRankReached}): the
     * correction never lands on a rank the naturalist did not give. Ranks the catalogue already holds win (one read
     * per rank query, as for a vision identification): only the ranks below the deepest catalogued one are created.
     * The identified rank has no common name and no sighting notes, and is described here from its page in one
     * text-generation call ({@link ArachnidRankDescriber}). A new family needs its hunting strategy from its own
     * description call, as for a vision identification: the identified family's call, else one for the new family
     * above the identified rank, which keeps that description and is not queued; a family whose call names none is
     * refused, counted ({@code huntingStrategyNamed}), never cut to the order. The identified rank is never queued;
     * other new parent ranks are saved with the placeholder and queued, with the catalogued parents still holding it.
     * No EOL page is cited here (there was no vision identification). The citations of the EOL facts the descriptions
     * state travel with the prepared write and are returned by {@link #commit}; one that breaks its own rules is counted
     * and left out. The naturalist's own links are the caller's to cite.
     */
    @Override
    public ArachnidCatalogIdentification prepare(PagePlacement page, Runnable beforeModelCall) {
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
        ArachnidRankName identified = identifiedName(rungs);

        // 2. WHICH RANKS ARE NEW -- one read per rank query: ranks the catalogue holds win
        HeldRanks held = heldRanks(names, rungs.size());
        int catalogued = held.deepest();

        // 3. THE DESCRIPTIONS -- the identified rank's, and a new family's above it for its hunting strategy: one
        // describer call, each family asked for its strategy
        boolean newFamily = catalogued < FAMILY && deepest >= FAMILY;
        Map<ArachnidRankName, String> toWrite = new LinkedHashMap<ArachnidRankName, String>();
        if (newFamily && deepest > FAMILY) {
            toWrite.put(names.familyName(), rungs.get(FAMILY).name());
        }
        if (catalogued < deepest) {
            toWrite.put(identified, rungs.get(deepest).name());
        }
        Map<ArachnidRankName, ArachnidRankDescriber.DescribedRank> described = Map.of();
        if (!toWrite.isEmpty()) {
            beforeModelCall.run();
            described = describer.describe(toWrite, proposedLineageOf(rungs), placement, EXTRAS_FOR_DESCRIPTIONS);
        }
        Map<Integer, RankDescription> written = new HashMap<Integer, RankDescription>();
        List<RankCitation> factRankCitations = new ArrayList<RankCitation>();
        for (int i = ORDER; i <= deepest; i++) {
            ArachnidRankDescriber.DescribedRank rank = described.get(names.rankName(i));
            if (rank == null) {
                continue;
            }
            written.put(i, rank.written());
            EntityRef rankRef = new EntityRef(ARACHNIDS_DOMAIN, (EntityName) names.rankName(i));
            for (OnlineSource fact : rank.citations()) {
                factRankCitations.add(new RankCitation(rankRef, fact, ArachnidRankDescriber.FACT_NOTE));
            }
        }
        @Nullable HuntingStrategy strategy = null;
        if (newFamily) {
            RankDescription family = written.get(FAMILY);
            strategy = family == null ? null : strategyIn(family.extrasJson(), methodObserver);
            boolean strategyNamed = strategy != null;
            methodObserver.state(s -> s
                    .isTrue(strategyNamed, "huntingStrategyNamed"))
                    .throwWhenInvalid();
        }

        // 4. RANKS TO DESCRIBE -- the parents above the identified rank: new ones saved with the placeholder (a new
        // family holds its call's text and is not), and catalogued ones still holding it; never the identified rank
        Set<ArachnidRankName> toDescribe = new LinkedHashSet<ArachnidRankName>();
        for (int i : held.placeholders()) {
            if (i < deepest) {
                toDescribe.add(names.rankName(i));
            }
        }
        for (int i = catalogued + 1; i < deepest; i++) {
            if (!written.containsKey(i)) {
                toDescribe.add(names.rankName(i));
            }
        }

        // 5. THE NEW RANKS -- no common names and no sighting notes; the parents hold the placeholder or their call's
        // text, the identified rank its description
        @Nullable ArachnidOrder order = null;
        @Nullable ArachnidFamily family = null;
        @Nullable ArachnidGenus genus = null;
        @Nullable ArachnidSpecies species = null;
        if (catalogued < ORDER) {
            order = new ArachnidOrder(names.orderName(), names.order(), pageDescriptionOf(ORDER, written), Set.of(),
                    placementOf(lineage, rungs.get(ORDER), methodObserver), pageOf(rungs.get(ORDER)));
        }
        if (newFamily) {
            family = new ArachnidFamily(names.familyName(), names.orderName(), names.family(),
                    pageDescriptionOf(FAMILY, written), Set.of(), strategy, null, pageOf(rungs.get(FAMILY)));
        }
        if (catalogued < GENUS && deepest >= GENUS) {
            genus = new ArachnidGenus(names.genusName(), names.familyName(), names.family(), names.genus(),
                    pageDescriptionOf(GENUS, written), Set.of(), pageOf(rungs.get(GENUS)));
        }
        if (catalogued < SPECIES && deepest >= SPECIES) {
            species = new ArachnidSpecies(names.speciesName(), names.genusName(), names.species(),
                    pageDescriptionOf(SPECIES, written), Set.of(), null, null, pageOf(rungs.get(SPECIES)));
        }

        // 6. CITATIONS -- of the facts the descriptions state, returned by commit; an invalid one is counted and left
        // out
        List<RankCitation> citations = validCitations(factRankCitations);

        // 7. THE CATALOGUE WRITE, PREPARED -- names and ranks only: no photo and no observation
        return new ArachnidCatalogIdentification(order, family, genus, species, identified, toDescribe, citations);
    }

    /**
     * Writes the prepared catalogue in one arachnids transaction, then publishes the ranks to describe. Returns the
     * identified rank and the prepared citations, which the caller writes now that the ranks are saved.
     */
    @Override
    public Catalogued commit(ArachnidCatalogIdentification prepared) {
        observer.arguments("commit", i -> i
                .aggregate(prepared, "prepared"))
                .throwWhenInvalid();
        transaction.execute(prepared);
        // after the commit: a worker that reads the ranks finds them
        if (!prepared.toDescribe().isEmpty()) {
            events.publish(ArachnidRanksToDescribe.of(prepared.toDescribe()));
        }
        return new Catalogued(new EntityRef(ARACHNIDS_DOMAIN, (EntityName) prepared.identified()),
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

    /** The chain as the describer's lineage: the Arachnida class and EOL's names of its ranks. */
    private static EolProposedLineage proposedLineageOf(List<Rung> rungs) {
        return new EolProposedLineage(null, ANCHOR, rungs.get(ORDER).name(),
                rungs.size() > FAMILY ? rungs.get(FAMILY).name() : null,
                rungs.size() > GENUS ? rungs.get(GENUS).name() : null,
                rungs.size() > SPECIES ? rungs.get(SPECIES).name() : null);
    }

    /** The description written for a rung from its page; the placeholder for one not described here. */
    private static Description pageDescriptionOf(int rung, Map<Integer, RankDescription> written) {
        RankDescription description = written.get(rung);
        return description != null ? description.description() : Description.PLACEHOLDER;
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
    private static ArachnidRankName identifiedName(List<Rung> rungs) {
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

    /** The last word of a binomial ({@code "Misumena vatia"} gives {@code "vatia"}). */
    private static String epithetOf(String binomial) {
        return binomial.substring(binomial.lastIndexOf(' ') + 1);
    }

    /**
     * The chain's taxonomic names and their catalogue slugs, each slug derived by the taxonomy kernel's Linnaean
     * contracts, so it is the slug the rank records' own name rules expect. A rank below the chain is null.
     */
    private record Names(TaxonomicOrder order, @Nullable TaxonomicFamily family, @Nullable TaxonomicGenus genus,
                         @Nullable TaxonomicSpecies species)
            implements LinnaeanOrder, LinnaeanFamily<ArachnidOrderName>, LinnaeanGenus<ArachnidFamilyName>,
            LinnaeanSpecies<ArachnidGenusName> {

        static Names of(List<Rung> rungs) {
            return new Names(
                    TaxonomicOrder.of(rungs.get(ORDER).name()),
                    rungs.size() > FAMILY ? TaxonomicFamily.of(rungs.get(FAMILY).name()) : null,
                    rungs.size() > GENUS ? TaxonomicGenus.of(rungs.get(GENUS).name()) : null,
                    rungs.size() > SPECIES ? TaxonomicSpecies.of(epithetOf(rungs.get(SPECIES).name())) : null);
        }

        @Override
        public ArachnidOrderName orderName() {
            return ArachnidOrderName.of(orderSlug());
        }

        @Override
        public ArachnidFamilyName familyName() {
            return ArachnidFamilyName.of(familySlug());
        }

        @Override
        public ArachnidGenusName genusName() {
            return ArachnidGenusName.of(genusSlug());
        }

        ArachnidSpeciesName speciesName() {
            return ArachnidSpeciesName.of(binomialSlug());
        }

        ArachnidRankName rankName(int rung) {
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
                && !arachnidQuery.species().findByNameSet(Set.of(names.speciesName())).isEmpty();
        List<ArachnidGenus> genera = depth > GENUS
                ? arachnidQuery.genera().findByNameSet(Set.of(names.genusName())).stream().toList() : List.of();
        if (genera.stream()
                .filter(methodObserver.validState(Level.WARN, (c, row) -> c.namedEntity(row, "storedGenus")))
                .anyMatch(row -> row.description().isPlaceholderText())) {
            placeholders.add(GENUS);
        }
        List<ArachnidFamily> families = depth > FAMILY
                ? arachnidQuery.families().findByNameSet(Set.of(names.familyName())).stream().toList() : List.of();
        if (families.stream()
                .filter(methodObserver.validState(Level.WARN, (c, row) -> c.namedEntity(row, "storedFamily")))
                .anyMatch(row -> row.description().isPlaceholderText())) {
            placeholders.add(FAMILY);
        }
        List<ArachnidOrder> orders = arachnidQuery.orders().findByNameSet(Set.of(names.orderName())).stream().toList();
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

    // ----- descriptions and the hunting strategy -----

    /** A rung's written description, with the citations of the EOL facts it states. */
    private record Described(RankDescription written, List<OnlineSource> citations) {
    }

    /**
     * Writes the rung's description from EOL's facts for its page when {@code facts} has them, else from its lineage.
     * A description that fell back to the placeholder states none of the facts, so it cites none.
     */
    private Described describe(Rung rung, @Nullable EolLineage lineage, RankFactsCollection facts) {
        @Nullable EolPageId pageId = rung.step() == null ? null : rung.step().pageId();
        @Nullable EolRankFacts read = pageId == null ? null : facts.forPage(pageId).orElse(null);
        // facts that fail their own rules are not stated: the rung is described from its lineage and cites nothing
        @Nullable EolRankFacts found = read != null && observer.state("describe", s -> s.valueObjectOrNull(read, "facts"))
                .observe(Level.WARN)
                .isNotValid() ? null : read;
        String source = found == null ? lineageSummary(lineage, rung) : found.text();
        RankDescription written = rankDescriptionWriter.describe(rung.name(), EXPERT_WORD, source,
                EXTRAS_FOR_DESCRIPTIONS);
        return new Described(written,
                found == null || Boolean.TRUE.equals(written.fallback()) ? List.of() : found.citations());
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

    /**
     * The hunting strategy a block of extras names; null when it names none, or (counted at WARN) a value that is none
     * of the enum's constants.
     */
    private static @Nullable HuntingStrategy strategyIn(@Nullable String extrasJson, MethodObserver methodObserver) {
        if (extrasJson == null) {
            return null;
        }
        try {
            JsonNode strategy = MAPPER.readTree(extrasJson).get(HUNTING_STRATEGY);
            if (strategy == null || strategy.isNull()) {
                return null;
            }
            // a value that is no constant of the enum is the model's to fix: counted, and treated as none named
            String named = strategy.isTextual() ? strategy.asText() : strategy.toString();
            if (methodObserver.state(s -> s
                    .enumValue(named, HuntingStrategy.class, HUNTING_STRATEGY))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return null;
            }
            return Enums.named(HuntingStrategy.class, named);
        } catch (Exception e) {
            // a block that is not JSON names no strategy; the description call or the cut to the order follows
            methodObserver.noticeError("extrasParse", e, Handling.SWALLOWED);
            return null;
        }
    }

    /**
     * The model's description for the rank it identified to and described; the one the inline family call wrote; the
     * placeholder for every other, which the background description replaces.
     */
    private static Description descriptionOf(int rung, int deepest, boolean modelDescribesDeepest,
                                             ProposedAnswer proposed, Map<Integer, RankDescription> written) {
        if (rung == deepest && modelDescribesDeepest) {
            return proposed.description();
        }
        RankDescription inline = written.get(rung);
        return inline != null ? inline.description() : Description.PLACEHOLDER;
    }

    private static Set<CommonName> commonNamesOf(int rung, int deepest, boolean modelDescribesDeepest,
                                                 ProposedAnswer proposed) {
        return rung == deepest && modelDescribesDeepest && StringUtils.isNotBlank(proposed.commonName())
                ? Set.of(CommonName.of(proposed.commonName())) : Set.of();
    }

    private static @Nullable String sightingNotesOf(int rung, int deepest, boolean modelDescribesDeepest,
                                                    ProposedAnswer proposed) {
        return rung == deepest && modelDescribesDeepest ? proposed.sightingNotes() : null;
    }

    // ----- the new order's clade -----

    /**
     * The deepest clade above the order on its EOL lineage, as the tree of life lays its clades over that lineage (a
     * read of the tree's snapshot, no select); never a clade at the order's own node. Otherwise the Arachnida floor:
     * with no EOL lineage for the order, counted at INFO as {@code lineagePlaced} (outside data, R29); with a view
     * that breaks its rules, or clades that stop above Arachnida, counted at WARN (the tree should have answered).
     */
    private CladeName placementOf(@Nullable EolLineage lineage, Rung order, MethodObserver methodObserver) {
        if (lineage == null || order.stepIndex() < 0) {
            methodObserver.refused("lineagePlaced").observe(Level.INFO);
            return ARACHNIDA;
        }
        CladeView view = treeOfLifeQuery.outlineOf(new EolLineage(lineage.steps().subList(0, order.stepIndex() + 1)));
        if (methodObserver.state(s -> s
                .readModel(view, "view"))
                .observe(Level.WARN)
                .isNotValid()) {
            return ARACHNIDA;
        }
        List<CladeName> clades = view.cladeAncestry().stream()
                .map(CladeStep::name)
                .filter(Objects::nonNull)
                .toList();
        if (methodObserver.state(s -> s
                .isTrue(clades.contains(ARACHNIDA), "arachnidaOnLineage"))
                .observe(Level.WARN)
                .isNotValid()) {
            return ARACHNIDA;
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
                .whenNotNull(landed, c -> c.isTrue(ARACHNIDS_DOMAIN.equals(landed.domain()), "landedHere"))
                .readModel(placement, "placement")
                .whenNotNull(placement, c -> c
                        .isTrue(placement.isPlaced(), "pagePlaced")
                        .whenNotNull(placement.placed(), d -> d.namedValue(placement.placed().pageId(), "pageId"))))
                .throwWhenInvalid();
        EolTaxon placed = placement.placed();
        return eolPageCitation(landed.name(), placed.pageId(), placed.canonicalName());
    }

    /**
     * The citations of each new rank, top-down: EOL's page, then the EOL facts {@code cited} holds for the rank. A step
     * without a page id is skipped, its facts with it, and counted at INFO (outside data that is fine as it is).
     * Best-effort: a page citation that cannot be built is noticed and left out, and so is a fact that breaks its own
     * rules; a missing argument is counted at WARN and nothing is cited.
     */
    private static List<RankCitation> rankCitations(List<Rung> newRungs, Names names,
                                                    Map<LinealRank, List<OnlineSource>> cited) {
        MethodObserver methodObserver = observer.forMethod("rankCitations");
        if (methodObserver.arguments(i -> i
                .notNull(newRungs, "newRungs")
                .noNullElements(newRungs, "newRungs")
                .notNull(names, "names")
                .notNull(cited, "cited")
                .whenNotNull(cited, c -> c.noNullElements(cited.values(), "cited")))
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
            EntityRef rankRef = new EntityRef(ARACHNIDS_DOMAIN, rankName);
            try {
                citations.add(new RankCitation(rankRef, eolPageCitation(rankName, pageId, rung.name()), PLACED_NOTE));
            } catch (Exception e) {
                // degraded: the identification goes on without this citation
                methodObserver.noticeError("citationBuild", e, Handling.SWALLOWED);
            }
            List<OnlineSource> facts = cited.getOrDefault(rung.rank(), List.of()).stream()
                    .filter(methodObserver.validArguments(Level.WARN, (i, fact) -> i.namedEntity(fact, "cited")))
                    .toList();
            for (OnlineSource fact : facts) {
                citations.add(new RankCitation(rankRef, fact, ArachnidRankDescriber.FACT_NOTE));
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
}
