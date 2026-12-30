package com.naturalist.vertebrates;

import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.Eol;
import com.naturalist.authority.eol.EolPageId;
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
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.Catalogued;
import com.naturalist.identification.FollowUpTurn;
import com.naturalist.identification.IdentificationReceiver;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.identification.PagePlacement;
import com.naturalist.identification.PlacedAnswer;
import com.naturalist.identification.ProposedAnswer;
import com.naturalist.identification.RankCitation;
import com.naturalist.identification.ReceiverExtras;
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
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Keeps the identifications the shared pipeline routes to vertebrates: the answers EOL places under Reptilia (or, when
 * EOL cannot place, the ones the model called a bird or a reptile). EOL keeps the birds under Reptilia, so this one
 * anchor covers the two groups the catalogue is open to and nothing else: a dog, a frog, a fish or a person never
 * reaches this receiver.
 *
 * <p>{@link #prepare} names the ranks from EOL's lineage when the answer was placed, else from the model's names, and
 * cuts at the first missing rung. One batched existence read per rank query decides which ranks are new (a rank already
 * catalogued is joined, never re-parented) and which catalogued ranks of the chain still hold the placeholder; those are
 * requested with the new ones, so a placeholder heals on the next identification to it or under it. Every new rank is
 * saved with the placeholder and asked to be described in the background ({@link VertebrateRanksToDescribe}): the reply
 * comes from a photo and words anyone may have written, so none of its text is saved. <b>Nor is any fact.</b> A snake
 * met this way has no venom record, and its page says nobody knows yet, until someone records one from a source.
 *
 * <p>A new order takes its group from its lineage ({@link #groupOf}), and is placed at the deepest clade on it. A new
 * family of Squamata is placed under the snakes or not by its lineage, and left unplaced without one, for no page may
 * call a snake a lizard on a guess. {@link #commit} writes the ranks in one vertebrates transaction. The receiver writes
 * no citation: {@code commit} returns them, for the pipeline to write once the ranks are saved.
 *
 * <p>An EOL page a naturalist named takes the other entry point, {@link #prepare(PagePlacement, Runnable)}: no model
 * answer, the names are the page's lineage down to its own rank, ranks the catalogue holds win, and the identified rank
 * is described inline from its page. {@link #catalogued(EolPlacement)} answers whether the catalogue already holds the
 * page's rank.
 */
@DomainService
class VertebrateIdentificationReceiver implements IdentificationReceiver<VertebrateCatalogIdentification> {

    /** EOL keeps the birds under this one, so it covers both groups the catalogue is open to. */
    private static final String ANCHOR = "Reptilia";

    /** The birds' class, in EOL's lineage and in the model's answer alike. */
    private static final String BIRDS = "Aves";

    /** What the model may call the class of a bird or a reptile when EOL cannot place it. */
    private static final Set<String> ANCHOR_ALIASES = Set.of(BIRDS, ANCHOR, "Sauropsida");

    /** The note on the citation of each new rank's EOL page. */
    private static final String PLACED_NOTE = "Placed by the Encyclopedia of Life";

    private static final String EXPERT_WORD = "vertebrate zoologist";

    /** The clades a new rank is placed in at the least: a bird's, a reptile's, and a snake family's. */
    private static final CladeName AVES = CladeName.of("aves");
    private static final CladeName REPTILIA = CladeName.of("reptilia");
    private static final CladeName SERPENTES = CladeName.of("serpentes");

    /** The order lizards and snakes share, whose families alone say which they are. */
    private static final VertebrateOrderName SQUAMATA = VertebrateOrderName.of("squamata");

    /** The snakes' suborder in EOL's lineage. */
    private static final String SNAKES = "Serpentes";

    private static final VertebratesDomain VERTEBRATES_DOMAIN = new VertebratesDomain();

    /** The ranks the catalogue keeps, top-down: a rung's index in a name chain. */
    private static final List<LinealRank> RUNGS =
            List.of(LinealRank.ORDER, LinealRank.FAMILY, LinealRank.GENUS, LinealRank.SPECIES);

    private static final int ORDER = 0;
    private static final int FAMILY = 1;
    private static final int GENUS = 2;
    private static final int SPECIES = 3;

    private static final Observer observer = Observer.forClass(VertebrateIdentificationReceiver.class);

    private final VertebrateQuery vertebrateQuery;
    private final TreeOfLifeQuery treeOfLifeQuery;
    private final VertebrateCatalogIdentificationTransaction transaction;
    private final DomainEvents events;
    // Describes inline the rank an EOL page names.
    private final VertebrateRankDescriber describer;

    VertebrateIdentificationReceiver(VertebrateQuery vertebrateQuery,
                                     TreeOfLifeQuery treeOfLifeQuery,
                                     VertebrateCatalogIdentificationTransaction transaction,
                                     DomainEvents events,
                                     VertebrateRankDescriber describer) {
        this.vertebrateQuery = vertebrateQuery;
        this.treeOfLifeQuery = treeOfLifeQuery;
        this.transaction = transaction;
        this.events = events;
        this.describer = describer;
    }

    @Override
    public DomainId domain() {
        return VERTEBRATES_DOMAIN;
    }

    @Override
    public String anchor() {
        return ANCHOR;
    }

    @Override
    public Set<String> anchorAliases() {
        return ANCHOR_ALIASES;
    }

    @Override
    public String expertWord() {
        return EXPERT_WORD;
    }

    /** None: no fact is ever taken from a model's answer, so it is asked for none. */
    @Override
    public Optional<ReceiverExtras> extras() {
        return Optional.empty();
    }

    /** The vertebrates have no feature reuse, so no second turn. */
    @Override
    public Optional<FollowUpTurn> followUp(PlacedAnswer answer) {
        observer.arguments("followUp", i -> i
                .valueObject(answer, "answer"))
                .throwWhenInvalid();
        return Optional.empty();
    }

    /**
     * Names, existence, the new order's group, the new ranks' clades and the citations, outside any
     * transaction; the catalogue write is {@link #commit}'s, which returns the citations. One that breaks its own
     * rules is counted and left out.
     */
    @Override
    public VertebrateCatalogIdentification prepare(PlacedAnswer answer, @Nullable String followUpReplyJson) {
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
        // a placed lineage with no order is outside data the catalogue cannot keep: refused as unplaceable, and the
        // pipeline deletes the staged photo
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

        int deepest = rungs.size() - 1;

        // 3. RANKS TO DESCRIBE -- new ones saved with the placeholder, and catalogued ones still holding it;
        // commit asks for them to be described in the background
        Set<VertebrateRankName> toDescribe = new LinkedHashSet<VertebrateRankName>();
        for (int i : held.placeholders()) {
            toDescribe.add(names.rankName(i));
        }
        for (int i = catalogued + 1; i <= deepest; i++) {
            toDescribe.add(names.rankName(i));
        }
        VertebrateRankName identified = names.rankName(deepest);

        // 4. THE NEW RANKS -- names only: no word of the reply is saved on a public page
        NewRanks added = newRanks(names, rungs, catalogued, lineage, proposed.lineage().className(), Map.of(),
                methodObserver);

        // 5. CITATIONS -- EOL's page for each new rank whose lineage step has one, built here, best-effort, and returned
        // by commit; an invalid one is counted and left out
        List<RankCitation> citations = lineage == null ? List.of()
                : validCitations(rankCitations(rungs.subList(catalogued + 1, deepest + 1), names));

        // 6. THE CATALOGUE WRITE, PREPARED -- names and ranks only: no photo and no observation
        return new VertebrateCatalogIdentification(added.order(), added.family(), added.genus(), added.species(),
                identified, toDescribe, citations);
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
        VertebrateRankName name = identifiedName(rungs);
        // a name EOL spells in a way the catalogue cannot slug is refused here, not by the read (J4)
        methodObserver.state(s -> s
                .entityName((EntityName) name, "pageName"))
                .throwWhenInvalid();
        boolean held = switch (name) {
            case VertebrateSpeciesName species -> vertebrateQuery.species().getByName(species).isPresent();
            case VertebrateGenusName genus -> vertebrateQuery.genera().getByName(genus).isPresent();
            case VertebrateFamilyName family -> vertebrateQuery.families().getByName(family).isPresent();
            case VertebrateOrderName order -> vertebrateQuery.orders().getByName(order).isPresent();
        };
        return held ? Optional.of(new EntityRef(VERTEBRATES_DOMAIN, (EntityName) name)) : Optional.empty();
    }

    /**
     * The catalogue write for an EOL page a naturalist named, with no model answer. The names are EOL's lineage down
     * to the page's own rank; a lineage that does not reach it is refused, counted ({@code pageRankReached}): the
     * correction never lands on a rank the naturalist did not give. Ranks the catalogue already holds win (one read
     * per rank query, as for a vision identification): only the ranks below the deepest catalogued one are created.
     * The identified rank has no common name, and is described here from its page in one text-generation call
     * ({@link VertebrateRankDescriber}); it is never queued. New parent ranks are saved with the placeholder and queued,
     * with the catalogued parents still holding it.
     * No EOL page is cited here (there was no vision identification). The citations of the EOL facts the description
     * states travel with the prepared write and are returned by {@link #commit}; one that breaks its own rules is counted
     * and left out. The naturalist's own links are the caller's to cite.
     */
    @Override
    public VertebrateCatalogIdentification prepare(PagePlacement page, Runnable beforeModelCall) {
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
        VertebrateRankName identified = identifiedName(rungs);

        // 2. WHICH RANKS ARE NEW -- one read per rank query: ranks the catalogue holds win
        HeldRanks held = heldRanks(names, rungs.size());
        int catalogued = held.deepest();

        // 3. THE DESCRIPTION -- the identified rank's, when it is new: one describer call
        Map<VertebrateRankName, VertebrateRankDescriber.CitedDescription> described = Map.of();
        if (catalogued < deepest) {
            // a new order whose group nobody can tell is refused before anything is charged
            if (catalogued < ORDER) {
                groupOf(lineage, null, methodObserver);
            }
            beforeModelCall.run();
            described = describer.describe(Map.of(identified, rungs.get(deepest).name()), proposedLineageOf(rungs), placement);
        }
        Map<Integer, Description> written = new HashMap<Integer, Description>();
        List<RankCitation> factCitations = new ArrayList<RankCitation>();
        VertebrateRankDescriber.@Nullable CitedDescription own = described.get(identified);
        if (own != null) {
            written.put(deepest, own.written().description());
            EntityRef rankRef = new EntityRef(VERTEBRATES_DOMAIN, (EntityName) identified);
            for (OnlineSource fact : own.citations()) {
                factCitations.add(new RankCitation(rankRef, fact, VertebrateRankDescriber.FACT_NOTE));
            }
        }

        // 4. RANKS TO DESCRIBE -- the parents above the identified rank: new ones saved with the placeholder, and
        // catalogued ones still holding it; never the identified rank
        Set<VertebrateRankName> toDescribe = new LinkedHashSet<VertebrateRankName>();
        for (int i : held.placeholders()) {
            if (i < deepest) {
                toDescribe.add(names.rankName(i));
            }
        }
        for (int i = catalogued + 1; i < deepest; i++) {
            toDescribe.add(names.rankName(i));
        }

        // 5. THE NEW RANKS -- no common names; the parents hold the placeholder, the identified rank its description
        NewRanks added = newRanks(names, rungs, catalogued, lineage, null, written, methodObserver);

        // 6. THE CATALOGUE WRITE, PREPARED -- names and ranks only: no photo and no observation. The citations are of the
        // facts the description states; an invalid one is counted and left out
        return new VertebrateCatalogIdentification(added.order(), added.family(), added.genus(), added.species(),
                identified, toDescribe, validCitations(factCitations));
    }

    /**
     * Writes the prepared catalogue in one vertebrates transaction, then asks for the ranks to be described. Returns the
     * identified rank and the prepared citations, which the caller writes now that the ranks are saved.
     */
    @Override
    public Catalogued commit(VertebrateCatalogIdentification prepared) {
        observer.arguments("commit", i -> i
                .aggregate(prepared, "prepared"))
                .throwWhenInvalid();
        transaction.execute(prepared);
        // after the commit: a worker that reads the ranks finds them
        if (!prepared.toDescribe().isEmpty()) {
            events.request(VertebrateRanksToDescribe.of(prepared.toDescribe()));
        }
        return new Catalogued(new EntityRef(VERTEBRATES_DOMAIN, (EntityName) prepared.identified()),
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

    /** The chain as the describer's lineage: Reptilia, which holds the birds too, and EOL's names of its ranks. */
    private static EolProposedLineage proposedLineageOf(List<Rung> rungs) {
        return new EolProposedLineage(null, ANCHOR, rungs.get(ORDER).name(),
                rungs.size() > FAMILY ? rungs.get(FAMILY).name() : null,
                rungs.size() > GENUS ? rungs.get(GENUS).name() : null,
                rungs.size() > SPECIES ? rungs.get(SPECIES).name() : null);
    }

    // ----- the names -----

    /** One name of the chain: its rank, the name as its source spells it, and its lineage step (EOL names only). */
    private record Rung(LinealRank rank, String name, EolLineage.@Nullable Step step, int stepIndex) {

        /** The EOL page of the lineage step: null for a name the model gave, or a step with no page. */
        @Nullable
        EolPageId pageId() {
            return step == null ? null : step.pageId();
        }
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
    private static VertebrateRankName identifiedName(List<Rung> rungs) {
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

    /** The last word of a binomial ({@code "Crotalus oreganus"} gives {@code "oreganus"}). */
    private static String epithetOf(String binomial) {
        return binomial.substring(binomial.lastIndexOf(' ') + 1);
    }

    /**
     * The chain's taxonomic names and their catalogue slugs, each slug derived by the taxonomy kernel's Linnaean
     * contracts, so it is the slug the rank records' own name rules expect. A rank below the chain is null.
     */
    private record Names(TaxonomicOrder order, @Nullable TaxonomicFamily family, @Nullable TaxonomicGenus genus,
                         @Nullable TaxonomicSpecies species)
            implements LinnaeanOrder, LinnaeanFamily<VertebrateOrderName>, LinnaeanGenus<VertebrateFamilyName>,
            LinnaeanSpecies<VertebrateGenusName> {

        private static Names of(List<Rung> rungs) {
            return new Names(
                    TaxonomicOrder.of(rungs.get(ORDER).name()),
                    rungs.size() > FAMILY ? TaxonomicFamily.of(rungs.get(FAMILY).name()) : null,
                    rungs.size() > GENUS ? TaxonomicGenus.of(rungs.get(GENUS).name()) : null,
                    rungs.size() > SPECIES ? TaxonomicSpecies.of(epithetOf(rungs.get(SPECIES).name())) : null);
        }

        @Override
        public VertebrateOrderName orderName() {
            return VertebrateOrderName.of(orderSlug());
        }

        @Override
        public VertebrateFamilyName familyName() {
            return VertebrateFamilyName.of(familySlug());
        }

        @Override
        public VertebrateGenusName genusName() {
            return VertebrateGenusName.of(genusSlug());
        }

        VertebrateSpeciesName speciesName() {
            return VertebrateSpeciesName.of(binomialSlug());
        }

        private VertebrateRankName rankName(int rung) {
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
                && !vertebrateQuery.species().findByNameSet(Set.of(names.speciesName())).isEmpty();
        List<VertebrateGenus> genera = depth > GENUS
                ? vertebrateQuery.genera().findByNameSet(Set.of(names.genusName())).stream().toList() : List.of();
        if (genera.stream()
                .filter(methodObserver.validState(Level.WARN, (c, row) -> c.namedEntity(row, "storedGenus")))
                .anyMatch(row -> row.description().isPlaceholderText())) {
            placeholders.add(GENUS);
        }
        List<VertebrateFamily> families = depth > FAMILY
                ? vertebrateQuery.families().findByNameSet(Set.of(names.familyName())).stream().toList() : List.of();
        if (families.stream()
                .filter(methodObserver.validState(Level.WARN, (c, row) -> c.namedEntity(row, "storedFamily")))
                .anyMatch(row -> row.description().isPlaceholderText())) {
            placeholders.add(FAMILY);
        }
        List<VertebrateOrder> orders = vertebrateQuery.orders().findByNameSet(Set.of(names.orderName())).stream().toList();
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

    // ----- the new ranks -----

    /** The ranks the catalogue does not hold yet, each null when it does or when it lies below the identified rank. */
    private record NewRanks(@Nullable VertebrateOrder order, @Nullable VertebrateFamily family,
                            @Nullable VertebrateGenus genus, @Nullable VertebrateSpecies species) {
    }

    /**
     * The chain's rungs below {@code catalogued}, the deepest one held, as new ranks: each with its lineage step's page,
     * no common name, and the description {@code written} holds for its rung, else the placeholder.
     */
    private NewRanks newRanks(Names names, List<Rung> rungs, int catalogued, @Nullable EolLineage lineage,
                              @Nullable String modelClass, Map<Integer, Description> written,
                              MethodObserver methodObserver) {
        int deepest = rungs.size() - 1;
        @Nullable VertebrateOrder order = null;
        @Nullable VertebrateFamily family = null;
        @Nullable VertebrateGenus genus = null;
        @Nullable VertebrateSpecies species = null;
        if (catalogued < ORDER) {
            VertebrateGroup group = groupOf(lineage, modelClass, methodObserver);
            order = new VertebrateOrder(names.orderName(), group, names.order(),
                    written.getOrDefault(ORDER, Description.PLACEHOLDER), Set.of(),
                    placementOf(group, lineage, rungs.get(ORDER), methodObserver), rungs.get(ORDER).pageId());
        }
        if (catalogued < FAMILY && deepest >= FAMILY) {
            family = new VertebrateFamily(names.familyName(), names.orderName(), names.family(),
                    written.getOrDefault(FAMILY, Description.PLACEHOLDER), Set.of(),
                    familyPlacementOf(names.orderName(), lineage, rungs.get(FAMILY), methodObserver),
                    rungs.get(FAMILY).pageId());
        }
        if (catalogued < GENUS && deepest >= GENUS) {
            genus = new VertebrateGenus(names.genusName(), names.familyName(), names.family(), names.genus(),
                    written.getOrDefault(GENUS, Description.PLACEHOLDER), Set.of(), rungs.get(GENUS).pageId());
        }
        if (catalogued < SPECIES && deepest >= SPECIES) {
            species = new VertebrateSpecies(names.speciesName(), names.genusName(), names.species(),
                    written.getOrDefault(SPECIES, Description.PLACEHOLDER), Set.of(), rungs.get(SPECIES).pageId());
        }
        return new NewRanks(order, family, genus, species);
    }

    /**
     * Whether a new order's animals are birds or reptiles: a bird's lineage holds Aves, a reptile's holds Reptilia and
     * not Aves. With no lineage, the class the model named says so. Sauropsida, which is both, says neither: that is
     * refused as unplaceable, counted ({@code groupNamed}), for the group is recorded once and every page below reads it.
     */
    private static VertebrateGroup groupOf(@Nullable EolLineage lineage, @Nullable String modelClass,
                                           MethodObserver methodObserver) {
        @Nullable VertebrateGroup group;
        if (lineage != null) {
            group = holds(lineage, lineage.steps().size(), BIRDS) ? VertebrateGroup.BIRD
                    : holds(lineage, lineage.steps().size(), ANCHOR) ? VertebrateGroup.REPTILE : null;
        } else {
            String named = StringUtils.strip(modelClass);
            group = BIRDS.equalsIgnoreCase(named) ? VertebrateGroup.BIRD
                    : ANCHOR.equalsIgnoreCase(named) ? VertebrateGroup.REPTILE : null;
        }
        if (group == null) {
            methodObserver.refused("groupNamed").throwWhenInvalid(() -> new IdentificationRefused(
                    IdentificationRefused.Reason.UNPLACEABLE, null, null));
        }
        return group;
    }

    /** Whether one of the lineage's first {@code depth} steps, from the root, is the taxon EOL names {@code name}. */
    private static boolean holds(EolLineage lineage, int depth, String name) {
        return lineage.steps().subList(0, depth).stream()
                .anyMatch(step -> name.equalsIgnoreCase(step.canonicalName()));
    }

    // ----- where a new rank sits in the tree of life -----

    /**
     * The deepest clade above the order on its EOL lineage, as the tree of life lays its clades over that lineage (a
     * read of the tree's snapshot, no select); never a clade at the order's own node. Otherwise its group's own clade,
     * aves or reptilia: with no EOL lineage for the order, counted at INFO as {@code lineagePlaced} (outside data); with
     * a view that breaks its rules, or clades that stop above the group's, counted at WARN (the tree should have
     * answered).
     */
    private CladeName placementOf(VertebrateGroup group, @Nullable EolLineage lineage, Rung order,
                                  MethodObserver methodObserver) {
        CladeName floor = group == VertebrateGroup.BIRD ? AVES : REPTILIA;
        if (lineage == null || order.stepIndex() < 0) {
            methodObserver.refused("lineagePlaced").observe(Level.INFO);
            return floor;
        }
        CladeView view = treeOfLifeQuery.outlineOf(new EolLineage(lineage.steps().subList(0, order.stepIndex() + 1)));
        if (methodObserver.state(s -> s
                .readModel(view, "view"))
                .observe(Level.WARN)
                .isNotValid()) {
            return floor;
        }
        List<CladeName> clades = view.cladeAncestry().stream()
                .map(CladeStep::name)
                .filter(Objects::nonNull)
                .toList();
        if (methodObserver.state(s -> s
                .isTrue(clades.contains(floor), "groupOnLineage"))
                .observe(Level.WARN)
                .isNotValid()) {
            return floor;
        }
        return clades.getLast();
    }

    /**
     * Where a new family sits when its order leaves it unsaid, which only Squamata does: with the snakes when its lineage
     * holds Serpentes, else in reptilia, which makes it a lizard's. With no EOL lineage nobody has said: null, counted at
     * INFO ({@code familyLineagePlaced}), and the family is listed as not sorted yet. A family of any other order is null.
     */
    private static @Nullable CladeName familyPlacementOf(VertebrateOrderName order, @Nullable EolLineage lineage,
                                                         Rung family, MethodObserver methodObserver) {
        if (!SQUAMATA.equals(order)) {
            return null;
        }
        if (lineage == null || family.stepIndex() < 0) {
            methodObserver.refused("familyLineagePlaced").observe(Level.INFO);
            return null;
        }
        return holds(lineage, family.stepIndex(), SNAKES) ? SERPENTES : REPTILIA;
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
                .whenNotNull(landed, c -> c.isTrue(VERTEBRATES_DOMAIN.equals(landed.domain()), "landedHere"))
                .readModel(placement, "placement")
                .whenNotNull(placement, c -> c
                        .isTrue(placement.isPlaced(), "pagePlaced")
                        .whenNotNull(placement.placed(), d -> d.namedValue(placement.placed().pageId(), "pageId"))))
                .throwWhenInvalid();
        EolTaxon placed = placement.placed();
        return eolPageCitation(landed.name(), placed.pageId(), placed.canonicalName());
    }

    /**
     * EOL's page as the citation of each new rank, top-down. A step without a page id is skipped and counted at INFO
     * (outside data that is fine as it is: EOL gives most bird orders none). Best-effort: a citation that cannot be built
     * is noticed and left out; a missing argument is counted at WARN and nothing is cited.
     */
    private static List<RankCitation> rankCitations(List<Rung> newRungs, Names names) {
        MethodObserver methodObserver = observer.forMethod("rankCitations");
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
            EolPageId pageId = rung.pageId();
            if (pageId == null) {
                methodObserver.refused("noPageId").observe(Level.INFO);
                continue;
            }
            EntityName rankName = (EntityName) names.rankName(RUNGS.indexOf(rung.rank()));
            try {
                citations.add(new RankCitation(new EntityRef(VERTEBRATES_DOMAIN, rankName),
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
        return observer.validArguments("validCitations", citations, "citations", Level.WARN,
                (i, citation) -> i.valueObject(citation, "citation"))
                .toList();
    }
}
