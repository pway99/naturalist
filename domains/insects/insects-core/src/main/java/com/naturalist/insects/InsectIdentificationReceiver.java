package com.naturalist.insects;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.AuthoritySource;
import com.naturalist.authority.Citation;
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
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValue;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.WebAddress;
import com.naturalist.events.DomainEvents;
import com.naturalist.featuresearch.FeatureSearch;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.Catalogued;
import com.naturalist.identification.FollowUpTurn;
import com.naturalist.identification.IdentificationReceiver;
import com.naturalist.identification.PagePlacement;
import com.naturalist.identification.PlacedAnswer;
import com.naturalist.identification.ProposedAnswer;
import com.naturalist.identification.RankCitation;
import com.naturalist.identification.ReceiverExtras;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.library.CitationQuery;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinnaeanFamily;
import com.naturalist.taxonomy.LinnaeanGenus;
import com.naturalist.taxonomy.LinnaeanOrder;
import com.naturalist.taxonomy.LinnaeanSpecies;
import com.naturalist.taxonomy.OrganismFeatureAssignment;
import com.naturalist.taxonomy.TaxonomicClassification;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;
import com.naturalist.taxonomy.TaxonomicOrder;
import com.naturalist.taxonomy.TaxonomicSpecies;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Keeps the identifications the shared pipeline routes to insects: the answers EOL places under Insecta (or, when
 * EOL cannot place, the ones the model called Insecta). It is the old insects identification command's catalogue,
 * moved: the pages to cite → new parent ranks → feature resolution → citations in {@link #prepare}, then the
 * transactional catalog write in {@link #commit}. Every external call finishes in {@code prepare}; the transaction
 * does pure DB writes. The receiver writes no citation: {@code commit} returns them, for the pipeline to write once the
 * ranks are saved.
 *
 * <p>The catalogue uses the model's names until the EOL identification design's step 3 places ranks from EOL's
 * lineage: the model's answer decides the identified rank. Each rank is cited to the EOL page the answer's placement
 * gave it, and a rank with none never gates the identification.
 *
 * <p>Its follow-up turn is the feature reuse: each proposed feature that resembles features already in the
 * catalogue goes back to the model with those candidates, and the model answers which to reuse.
 */
@DomainService
class InsectIdentificationReceiver implements IdentificationReceiver<CatalogIdentification> {

    private static final String ANCHOR = "Insecta";

    private static final String EXPERT_WORD = "entomologist";

    private static final InsectsDomain INSECTS_DOMAIN = new InsectsDomain();

    /** The insects block of the identification tool: today's guilds and beneficial fields. */
    private static final ReceiverExtras EXTRAS = new ReceiverExtras("insect", """
            {
              "guilds":     { "type": "array", "items": { "type": "string", "enum": ["PARASITOID","PREDATOR","APEX_PREDATOR","POLLINATOR","DECOMPOSER","FOOD_WEB","MIGRATORY","KEYSTONE"] }, "description": "Functional ecological guilds" },
              "beneficial": { "type": "boolean", "description": "Whether this insect is beneficial in a garden/agricultural context" }
            }
            """,
            "Fill this when the subject is an insect: its functional ecological guilds from the allowed list, and "
                    + "whether it is beneficial in a garden or agricultural context.");

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final AuthoritySource VISION_SUGGESTED =
            new AuthoritySource("ref", "Suggested Reference");

    /** The note on the citation of each rank a vision identification cites. */
    private static final String VISION_NOTE = "Identified via vision";

    private static final Observer observer = Observer.forClass(InsectIdentificationReceiver.class);

    // Reads whether a rank's EOL citation name already cites another page.
    private final CitationQuery citationQuery;
    private final InsectQuery insectQuery;
    // Surfaces similar existing features for the follow-up reuse-or-new resolution.
    private final FeatureSearch<InsectFeatureId> featureSearch;
    private final DomainEvents events;
    private final InsectCatalogIdentificationTransaction transaction;
    // Describes the rank an EOL page names, inline, when the page path creates it.
    private final InsectRankDescriber describer;

    InsectIdentificationReceiver(DomainEvents events,
                                 CitationQuery citationQuery,
                                 InsectQuery insectQuery,
                                 FeatureSearch<InsectFeatureId> featureSearch,
                                 InsectCatalogIdentificationTransaction transaction,
                                 InsectRankDescriber describer) {
        Objects.requireNonNull(events, "events");
        Objects.requireNonNull(citationQuery, "citationQuery");
        Objects.requireNonNull(insectQuery, "insectQuery");
        Objects.requireNonNull(featureSearch, "featureSearch");
        Objects.requireNonNull(transaction, "transaction");
        Objects.requireNonNull(describer, "describer");
        this.events = events;
        this.citationQuery = citationQuery;
        this.insectQuery = insectQuery;
        this.featureSearch = featureSearch;
        this.transaction = transaction;
        this.describer = describer;
    }

    @Override
    public DomainId domain() {
        return INSECTS_DOMAIN;
    }

    @Override
    public String anchor() {
        return ANCHOR;
    }

    @Override
    public Set<String> anchorAliases() {
        return Set.of(ANCHOR);
    }

    @Override
    public String expertWord() {
        return EXPERT_WORD;
    }

    @Override
    public Optional<ReceiverExtras> extras() {
        return Optional.of(EXTRAS);
    }

    /**
     * Searches each proposed feature value for similar existing features and, only when at least one value has
     * candidates, asks the model to resolve each such value to an existing feature (reuse) or a new one.
     */
    @Override
    public Optional<FollowUpTurn> followUp(PlacedAnswer answer) {
        observer.arguments("followUp", i -> i
                .valueObject(answer, "answer"))
                .throwWhenInvalid();
        Map<String, List<String>> candidatesByProposed = new LinkedHashMap<String, List<String>>();
        similarFeatures(answer.proposed()).forEach((value, matches) ->
                candidatesByProposed.put(value, matches.stream().map(FeatureSearch.FeatureMatch::value).toList()));
        if (candidatesByProposed.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new FollowUpTurn(buildCandidatesJson(candidatesByProposed), buildResolveToolSchema()));
    }

    /**
     * EOL's pages, the ranks to describe, feature resolution and citations, outside any transaction; the catalog
     * write is {@link #commit}'s.
     */
    @Override
    public CatalogIdentification prepare(PlacedAnswer answer, @Nullable String followUpReplyJson) {
        MethodObserver methodObserver = observer.forMethod("prepare");
        methodObserver.arguments(i -> i
                .valueObject(answer, "answer"))
                .throwWhenInvalid();
        ProposedAnswer proposed = answer.proposed();

        // 1. THE MODEL'S NAMES -- the identified rank and its taxonomy; a binomial under another genus is refused,
        // so its epithet is never kept under the wrong genus
        TaxonomicClassification taxonomy = taxonomyOf(proposed.lineage());
        methodObserver.state(s -> s
                .isTrue(binomialStartsWithGenus(proposed.lineage()), "binomialStartsWithGenus")
                .valueObject(taxonomy, "taxonomy"))
                .throwWhenInvalid();
        // the pages of the lineage EOL placed the answer on, by the name each rank is catalogued under
        Map<InsectRankName, EolPageId> pages = pagesOf(answer.placement(), taxonomy);
        IdentifiedRankEntity identifiedEntity = buildIdentifiedEntity(proposed.identifiedRank(),
                proposed.description(), Set.of(CommonName.of(proposed.commonName())), proposed.sightingNotes(),
                taxonomy, pages);
        InsectRankName rankName = identifiedEntity.rankName();

        // 2. EOL'S PAGES TO CITE -- those its placement gave; an answer it did not place, or a rank it has no page
        // for under this name, cites none
        Map<InsectRankName, Set<AuthorityReference>> authorityRefs = eolReferences(pages, rankName);
        methodObserver.state(s -> s
                .isTrue(authorityRefs.containsKey(rankName), "eolPageOfRank"))
                .observe(Level.INFO);
        // the model's suggested page is best-effort: a malformed address is counted and left out
        WebAddress referenceUrl = proposed.referenceUrl();
        if (referenceUrl != null && !methodObserver.state(s -> s
                .webAddress(referenceUrl, "referenceUrl"))
                .observe(Level.WARN)
                .isNotValid()) {
            authorityRefs.putIfAbsent(rankName, Set.of(
                    new AuthorityReference(VISION_SUGGESTED, referenceUrl)));
        }

        // 3. RANKS TO DESCRIBE -- new parents saved with the placeholder, and catalogued ranks still holding it (the
        // identified rank included); commit publishes them to be described in the background
        Set<InsectRankName> ranksToDescribe = ranksToDescribe(taxonomy, rankName);

        // 4. FEATURE RESOLUTION -- queries only; the reuse the model chose in the follow-up turn, if it ran
        List<RankFeatures> combined = new ArrayList<RankFeatures>();
        combined.add(new RankFeatures(rankName, proposed.features()));
        Map<String, String> reuse = followUpReplyJson == null ? Map.of() : parseResolution(followUpReplyJson);
        Map<String, InsectFeatureId> candidateIds = reuse.isEmpty() ? Map.of() : candidateIds(proposed);
        // the features the rank already carries: assigned once, so never prepared again
        InsectEntityCollections.AssignedFeatureCollection carried =
                insectQuery.features().findAssignedTo(Set.of(rankName));
        methodObserver.state(s -> s
                .behavioralCollection(carried, "carriedFeatures"))
                .throwWhenInvalid();
        FeatureResolution featureResolution = resolveFeatures(combined, reuse, candidateIds, carried);

        // 5. CITATIONS -- built here, best-effort, and returned by commit; an invalid one is counted and left out
        List<RankCitation> citations = validCitations(visionCitations(authorityRefs));

        // 6. THE CATALOG WRITE, PREPARED -- names and ranks only: no photo and no observation
        return new CatalogIdentification(
                identifiedEntity, taxonomy,
                featureResolution.newFeatures(), featureResolution.assignments(),
                ranksToDescribe, citations, parentPages(pages, rankName));
    }

    /**
     * The rank the catalogue holds for the placed taxon, named from EOL's lineage as {@link #prepare(PagePlacement,
     * Runnable)} names the rank it creates ({@link #identifiedName}): one read, of that rank's kind. A lineage that
     * cannot name the rank holds none. A page of a rank the catalogue does not keep is refused, counted
     * ({@code identifiableRank}). A name EOL spells that slugs to no catalogue name is refused before the read,
     * counted ({@code pageName}).
     */
    @Override
    public Optional<EntityRef> catalogued(EolPlacement placement) {
        MethodObserver methodObserver = observer.forMethod("catalogued");
        methodObserver.arguments(i -> i
                .readModel(placement, "placement")
                .whenNotNull(placement, c -> c.isTrue(placement.isPlaced(), "pagePlaced")))
                .throwWhenInvalid();
        String rank = identifiableRank(methodObserver, placement.placed());
        Map<String, String> eolNames = namesByRank(placement.lineage());
        EolProposedLineage eolLineage = eolLineageOf(eolNames);
        @Nullable InsectRankName name = binomialStartsWithGenus(eolLineage)
                ? identifiedName(rank, eolTaxonomyOf(eolNames))
                : null;
        if (name == null) {
            return Optional.empty();
        }
        // a name EOL spells in a way the catalogue cannot slug is refused here, not by the read (J4)
        methodObserver.state(s -> s
                .entityName((EntityName) name, "pageName"))
                .throwWhenInvalid();
        boolean held = switch (name) {
            case InsectSpeciesName species -> insectQuery.species().getByName(species).isPresent();
            case InsectGenusName genus -> insectQuery.genera().getByName(genus).isPresent();
            case InsectFamilyName family -> insectQuery.families().getByName(family).isPresent();
            case InsectOrderName order -> insectQuery.orders().getByName(order).isPresent();
            case InsectSubspeciesName subspecies -> false;
        };
        return held ? Optional.of(new EntityRef(INSECTS_DOMAIN, (EntityName) name)) : Optional.empty();
    }

    /**
     * The catalogue write for an EOL page a naturalist named, with no model answer. Ranks the catalogue already holds
     * win: the deepest of order, family and genus it holds on the page's lineage (by slug, one read per rank kind)
     * gives the taxonomy above it from its own records, and EOL's names are used only below it, so EOL's placement of
     * a catalogued genus elsewhere never adds a family. The identified rank has no common name, no features and no
     * sighting notes, and is described here from its page in one text-generation call; it is never queued. New parent
     * ranks and catalogued placeholders above it are queued as for a vision identification. The citations of the
     * EOL facts the description states travel with the prepared write and are returned by {@link #commit}; one that
     * breaks its own rules is counted and left out. The naturalist's own links are the caller's to cite.
     */
    @Override
    public CatalogIdentification prepare(PagePlacement page, Runnable beforeModelCall) {
        MethodObserver methodObserver = observer.forMethod("prepare");
        methodObserver.arguments(i -> i
                .valueObject(page, "page")
                .notNull(beforeModelCall, "beforeModelCall"))
                .throwWhenInvalid();
        EolPlacement placement = page.placement();
        EolTaxon placed = placement.placed();
        String rank = identifiableRank(methodObserver, placed);
        int identifiedLevel = RANK_LEVELS.indexOf(rank);

        // 1. EOL'S NAMES -- by rank, from the lineage; the page's own step, last, names its rank
        Map<String, String> eolNames = namesByRank(placement.lineage());
        EolProposedLineage eolLineage = eolLineageOf(eolNames);
        methodObserver.state(s -> s
                .isTrue(binomialStartsWithGenus(eolLineage), "binomialStartsWithGenus"))
                .throwWhenInvalid();

        // 2. THE CATALOGUE'S ANCESTORS -- the deepest catalogued rank above the identified one, by EOL's name, and the
        // catalogue's own parents of it: one read per rank kind. A name built from EOL's is refused, counted
        // (pageName), before it is read (J4); the catalogue's own names are not checked again.
        @Nullable InsectGenusName eolGenusName = identifiedLevel > GENUS_LEVEL && eolNames.get("genus") != null
                ? InsectGenusName.of(slugOf(eolNames.get("genus"))) : null;
        methodObserver.state(s -> s
                .entityNameOrNull(eolGenusName, "pageName"))
                .throwWhenInvalid();
        @Nullable InsectGenusInfo genus = eolGenusName != null
                ? insectQuery.genera().getByName(eolGenusName).orElse(null)
                : null;
        @Nullable InsectFamilyName eolFamilyName = genus == null && eolNames.get("family") != null
                ? InsectFamilyName.of(slugOf(eolNames.get("family"))) : null;
        methodObserver.state(s -> s
                .entityNameOrNull(eolFamilyName, "pageName"))
                .throwWhenInvalid();
        @Nullable InsectFamilyName familyName = genus != null ? genus.familyName() : eolFamilyName;
        @Nullable InsectFamilyInfo family = identifiedLevel > FAMILY_LEVEL && familyName != null
                ? insectQuery.families().getByName(familyName).orElse(null)
                : null;
        @Nullable InsectOrderName eolOrderName = family == null && eolNames.get("order") != null
                ? InsectOrderName.of(slugOf(eolNames.get("order"))) : null;
        methodObserver.state(s -> s
                .entityNameOrNull(eolOrderName, "pageName"))
                .throwWhenInvalid();
        @Nullable InsectOrderName orderName = family != null ? family.orderName() : eolOrderName;
        @Nullable InsectOrderInfo order = identifiedLevel > ORDER_LEVEL && orderName != null
                ? insectQuery.orders().getByName(orderName).orElse(null)
                : null;
        // a catalogued rank's parent is catalogued too: a missing one would be inserted under EOL's name instead
        methodObserver.state(s -> s
                .isTrue(genus == null || family != null, "cataloguedFamily")
                .isTrue(family == null || order != null, "cataloguedOrder"))
                .throwWhenInvalid();
        // a stored rank that breaks its own rules is counted; its names still place the new rank under it
        methodObserver.state(s -> s
                .namedEntityOrNull(genus, "genusInfo")
                .namedEntityOrNull(family, "familyInfo")
                .namedEntityOrNull(order, "orderInfo"))
                .observe(Level.WARN);

        // 3. THE TAXONOMY -- the catalogue's names above, EOL's below
        TaxonomicClassification taxonomy = new TaxonomicClassification(
                order != null ? order.order() : taxonomicOrNull(eolNames.get("order"), TaxonomicOrder::of),
                family != null ? family.family() : taxonomicOrNull(eolNames.get("family"), TaxonomicFamily::of),
                genus != null ? genus.genus() : taxonomicOrNull(eolNames.get("genus"), TaxonomicGenus::of),
                eolNames.get("species") != null ? TaxonomicSpecies.of(epithetOf(eolNames.get("species"))) : null);
        methodObserver.state(s -> s
                .valueObject(taxonomy, "taxonomy"))
                .throwWhenInvalid();

        // 4. THE IDENTIFIED RANK, DESCRIBED INLINE -- from its page's facts; the writer's features are not kept
        // the rank's own name rules are checked before the model is called; it is named as catalogued looks it up
        buildIdentifiedEntity(rank, Description.PLACEHOLDER, Set.of(), null, taxonomy, Map.of());
        @Nullable InsectRankName rankName = identifiedName(rank, taxonomy);
        methodObserver.state(s -> s
                .notNull(rankName, "identifiedName")
                .whenNotNull(rankName, c -> c.entityName((EntityName) rankName, "pageName")))
                .throwWhenInvalid();
        beforeModelCall.run();
        Map<InsectRankName, InsectRankDescriber.DescribedRank> described =
                describer.describe(Map.of(rankName, placed.canonicalName()), lineageOf(taxonomy), placement);
        InsectRankDescriber.DescribedRank written = described.get(rankName);
        methodObserver.state(s -> s
                .notNull(written, "rankDescribed"))
                .throwWhenInvalid();
        Description description = written.written().description();
        // the identified rank is the page the naturalist named; the parents take their lineage steps' pages
        Map<InsectRankName, EolPageId> pages = new LinkedHashMap<InsectRankName, EolPageId>(pagesOf(placement, taxonomy));
        pages.put(rankName, placed.pageId());
        IdentifiedRankEntity identifiedEntity = buildIdentifiedEntity(rank, description, Set.of(), null, taxonomy, pages);

        // 5. RANKS TO DESCRIBE -- the ranks above the identified one: new ones saved with the placeholder, and
        // catalogued ones still holding it; never the identified rank
        TaxonomySlugs slugs = new TaxonomySlugs(taxonomy);
        Set<InsectRankName> ranksToDescribe = new LinkedHashSet<InsectRankName>();
        if (identifiedLevel > GENUS_LEVEL && toDescribe(genus == null ? null : genus.description())) {
            ranksToDescribe.add(slugs.genusName());
        }
        if (identifiedLevel > FAMILY_LEVEL && toDescribe(family == null ? null : family.description())) {
            ranksToDescribe.add(slugs.familyName());
        }
        if (identifiedLevel > ORDER_LEVEL && toDescribe(order == null ? null : order.description())) {
            ranksToDescribe.add(slugs.orderName());
        }

        // 6. CITATIONS -- of the facts the description states, returned by commit; an invalid one is counted and left
        // out
        EntityRef identified = new EntityRef(INSECTS_DOMAIN, (EntityName) rankName);
        List<RankCitation> citations = validCitations(written.citations().stream()
                .map(fact -> new RankCitation(identified, fact, InsectRankDescriber.FACT_NOTE))
                .toList());

        // 7. THE CATALOG WRITE, PREPARED -- names and ranks only: no features, no photo and no observation
        return new CatalogIdentification(identifiedEntity, taxonomy, List.of(), List.of(), ranksToDescribe,
                citations, parentPages(pages, rankName));
    }

    /**
     * Writes the prepared catalogue in one insects transaction, then publishes the ranks to describe. Returns the
     * identified rank and the prepared citations, which the caller writes now that the ranks are saved.
     */
    @Override
    public Catalogued commit(CatalogIdentification prepared) {
        observer.arguments("commit", i -> i
                .aggregate(prepared, "prepared"))
                .throwWhenInvalid();
        transaction.execute(prepared);
        if (!prepared.ranksToDescribe().isEmpty()) {
            events.publish(InsectRanksToDescribe.of(prepared.ranksToDescribe()));
        }
        return new Catalogued(new EntityRef(INSECTS_DOMAIN, (EntityName) prepared.identifiedEntity().rankName()),
                prepared.citations());
    }

    // ----- an EOL page's names -----

    /** The ranks a page may name, broadest first: their index is their depth. */
    private static final List<String> RANK_LEVELS = List.of("ORDER", "FAMILY", "GENUS", "SPECIES");

    private static final int ORDER_LEVEL = 0;

    private static final int FAMILY_LEVEL = 1;

    private static final int GENUS_LEVEL = 2;

    /**
     * The page's rank as the catalogue names it ({@code ORDER}, {@code FAMILY}, {@code GENUS} or {@code SPECIES});
     * any other rank, or none, is refused, counted.
     */
    private static String identifiableRank(MethodObserver methodObserver, EolTaxon placed) {
        String rank = placed.rank() == null ? null : NamedValues.value(placed.rank()).toUpperCase(Locale.ROOT);
        methodObserver.state(s -> s
                .isTrue(rank != null && RANK_LEVELS.contains(rank), "identifiableRank"))
                .throwWhenInvalid();
        return rank;
    }

    /**
     * The catalogue's name of the rank a page identifies, by the taxonomy kernel's slugs of {@code taxonomy}: the one
     * derivation {@link #catalogued} looks a page's rank up by and {@link #prepare(PagePlacement, Runnable)} creates it
     * under, so a rank a page created is found again. Null when the taxonomy lacks a valid part the name needs.
     */
    private static @Nullable InsectRankName identifiedName(String rank, TaxonomicClassification taxonomy) {
        TaxonomySlugs slugs = new TaxonomySlugs(taxonomy);
        return switch (rank) {
            case "SPECIES" -> isValid(taxonomy.genus()) && isValid(taxonomy.species())
                    ? InsectSpeciesName.of(slugs.binomialSlug()) : null;
            case "GENUS" -> isValid(taxonomy.genus()) ? slugs.genusName() : null;
            case "FAMILY" -> isValid(taxonomy.family()) ? slugs.familyName() : null;
            default -> isValid(taxonomy.order()) ? slugs.orderName() : null;
        };
    }

    private static boolean isValid(@Nullable NamedValue<?> value) {
        return value != null && value.isValid();
    }

    /** EOL's names of the order, family, genus and binomial, as a lineage. */
    private static EolProposedLineage eolLineageOf(Map<String, String> eolNames) {
        return new EolProposedLineage(null, null, eolNames.get("order"),
                eolNames.get("family"), eolNames.get("genus"), eolNames.get("species"));
    }

    /** EOL's names alone as a taxonomy: the species as its epithet. */
    private static TaxonomicClassification eolTaxonomyOf(Map<String, String> eolNames) {
        return new TaxonomicClassification(
                taxonomicOrNull(eolNames.get("order"), TaxonomicOrder::of),
                taxonomicOrNull(eolNames.get("family"), TaxonomicFamily::of),
                taxonomicOrNull(eolNames.get("genus"), TaxonomicGenus::of),
                eolNames.get("species") != null ? TaxonomicSpecies.of(epithetOf(eolNames.get("species"))) : null);
    }

    /** The lineage's canonical names by EOL's rank word, for the ranks the catalogue keeps; a deeper step wins. */
    private static Map<String, String> namesByRank(EolLineage lineage) {
        Map<String, String> names = new HashMap<String, String>();
        for (EolLineage.Step step : lineage.steps()) {
            String word = step.rank() == null ? null : NamedValues.value(step.rank());
            if (word != null && RANK_LEVELS.contains(word.toUpperCase(Locale.ROOT))) {
                names.put(word.toLowerCase(Locale.ROOT), step.canonicalName());
            }
        }
        return names;
    }

    /** A canonical name as the catalogue slugs it: lower-cased, whitespace runs joined by single hyphens. */
    private static String slugOf(String canonicalName) {
        return canonicalName.strip().toLowerCase(Locale.ROOT).replaceAll("[\\s_]+", "-");
    }

    private static <T> @Nullable T taxonomicOrNull(@Nullable String name, Function<String, T> of) {
        return name == null ? null : of.apply(name);
    }

    /** The taxonomy as the describer's lineage: the Insecta class, its ranks, and the species as a binomial. */
    private static EolProposedLineage lineageOf(TaxonomicClassification taxonomy) {
        return new EolProposedLineage(null, ANCHOR,
                NamedValues.value(taxonomy.order()),
                taxonomy.family() == null ? null : NamedValues.value(taxonomy.family()),
                taxonomy.genus() == null ? null : NamedValues.value(taxonomy.genus()),
                taxonomy.genus() == null || taxonomy.species() == null ? null
                        : NamedValues.value(taxonomy.genus()) + " " + NamedValues.value(taxonomy.species()));
    }

    /**
     * Whether a rank above a page's identified rank is described in the background, from its stored description
     * (null when the catalogue holds no row of it): a new rank is saved with the placeholder, so it is; a catalogued
     * one is when it still holds the placeholder.
     */
    private static boolean toDescribe(@Nullable Description stored) {
        return stored == null || stored.isPlaceholderText();
    }

    // ----- the model's names -----

    /**
     * The lineage's order, family and genus, and the species epithet: the lineage names the species by its full
     * binomial, and the catalog keeps the epithet beside its genus.
     */
    private static TaxonomicClassification taxonomyOf(EolProposedLineage lineage) {
        return new TaxonomicClassification(
                TaxonomicOrder.of(lineage.order()),
                lineage.family() != null ? TaxonomicFamily.of(lineage.family()) : null,
                lineage.genus() != null ? TaxonomicGenus.of(lineage.genus()) : null,
                lineage.species() != null ? TaxonomicSpecies.of(epithetOf(lineage.species())) : null);
    }

    /**
     * Whether the lineage's binomial opens with its genus ({@code "Battus philenor"} under {@code Battus}); vacuously
     * true when either is missing, which the identified rank's own checks catch.
     */
    private static boolean binomialStartsWithGenus(EolProposedLineage lineage) {
        if (lineage.species() == null || lineage.genus() == null) {
            return true;
        }
        String binomial = lineage.species().strip();
        int space = binomial.indexOf(' ');
        return space < 0 || binomial.substring(0, space).equalsIgnoreCase(lineage.genus().strip());
    }

    /** The last word of a binomial ({@code "Battus philenor"} → {@code "philenor"}); a lone word as it is. */
    private static String epithetOf(String species) {
        String trimmed = species.strip();
        int space = trimmed.lastIndexOf(' ');
        return space < 0 ? trimmed : trimmed.substring(space + 1);
    }

    // ----- feature reuse (the follow-up turn) -----

    /** The proposed feature values, trimmed, lower-cased and without blanks, in the model's order. */
    private static LinkedHashSet<String> normalizedFeatures(ProposedAnswer proposed) {
        return proposed.features().stream()
                .map(value -> value.trim().toLowerCase())
                .filter(value -> !value.isBlank())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Each proposed value that has similar existing features, with them: one corpus pass for them all. */
    private Map<String, List<FeatureSearch.FeatureMatch<InsectFeatureId>>> similarFeatures(ProposedAnswer proposed) {
        Map<String, List<FeatureSearch.FeatureMatch<InsectFeatureId>>> similar =
                new LinkedHashMap<>();
        featureSearch.findSimilarToEach(normalizedFeatures(proposed), 5).forEach((value, matches) -> {
            if (!matches.isEmpty()) {
                similar.put(value, matches);
            }
        });
        return similar;
    }

    /**
     * The ids of the candidates the follow-up turn offered, by value. The search runs again here because the
     * receiver keeps nothing between {@link #followUp} and {@link #prepare}.
     */
    private Map<String, InsectFeatureId> candidateIds(ProposedAnswer proposed) {
        Map<String, InsectFeatureId> ids = new HashMap<String, InsectFeatureId>();
        similarFeatures(proposed).values().forEach(matches ->
                matches.forEach(match -> ids.putIfAbsent(match.value(), match.id())));
        return ids;
    }

    /**
     * Serializes the proposed values that have candidates as the follow-up tool result:
     * {@code {"features":[{"proposed":"<value>","candidates":["<existing value>",...]},...]}}.
     */
    private static String buildCandidatesJson(Map<String, List<String>> candidatesByProposed) {
        List<Map<String, Object>> features = new ArrayList<Map<String, Object>>();
        candidatesByProposed.forEach((proposed, candidates) ->
                features.add(Map.of("proposed", proposed, "candidates", candidates)));
        try {
            return MAPPER.writeValueAsString(Map.of("features", features));
        } catch (Exception e) {
            observer.noticeError("buildCandidatesJson", "jsonSerialize", e, Handling.WRAPPED);
            throw new IllegalStateException("Failed to serialize feature candidates for the follow-up turn", e);
        }
    }

    /**
     * The follow-up tool: per proposed value, the model returns a decision to
     * {@code reuse} an existing feature (naming which) or mint a {@code new} one.
     */
    private static FollowUpTurn.ToolSchemaText buildResolveToolSchema() {
        String schema = """
                {
                  "type": "object",
                  "required": ["resolutions"],
                  "properties": {
                    "resolutions": {
                      "type": "array",
                      "description": "One entry per proposed feature value you were given candidates for.",
                      "items": {
                        "type": "object",
                        "required": ["proposed", "decision"],
                        "properties": {
                          "proposed":      { "type": "string", "description": "The proposed feature value, echoed back verbatim" },
                          "decision":      { "type": "string", "enum": ["reuse", "new"], "description": "reuse an existing feature ONLY when it is genuinely the same morphological trait; otherwise new" },
                          "existingValue": { "type": ["string", "null"], "description": "When decision is reuse, the exact existing candidate value to reuse; null when new" }
                        }
                      }
                    }
                  }
                }
                """;
        return new FollowUpTurn.ToolSchemaText("resolve_features",
                "Resolve each proposed feature to an existing feature (reuse) or a new one. "
                        + "Reuse an existing feature ONLY when it denotes the same trait; when in "
                        + "doubt, choose new.",
                schema);
    }

    /**
     * Parses the follow-up resolution into {@code proposed-normalized-value → existing-value}
     * for {@code reuse} decisions only. Values the model marked {@code new} (or left without
     * an {@code existingValue}) are absent from the map, so they mint as before.
     */
    private static Map<String, String> parseResolution(String resolutionJson) {
        MethodObserver methodObserver = observer.forMethod("parseResolution");
        Map<String, String> reuse = new HashMap<String, String>();
        try {
            JsonNode node = MAPPER.readTree(resolutionJson);
            JsonNode resolutions = node.get("resolutions");
            if (methodObserver.state(s -> s
                    .isTrue(resolutions != null && resolutions.isArray(), "resolutionsArray"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                return Map.of();
            }
            for (JsonNode r : resolutions) {
                if (methodObserver.state(s -> s
                        .isTrue(r.hasNonNull("proposed"), "proposedPresent")
                        .isTrue(r.hasNonNull("decision"), "decisionPresent"))
                        .observe(Level.WARN)
                        .isNotValid()) {
                    continue;
                }
                if (!"reuse".equals(r.get("decision").asText())) continue;
                if (methodObserver.state(s -> s.isTrue(r.hasNonNull("existingValue"), "existingValuePresent"))
                        .observe(Level.WARN)
                        .isNotValid()) {
                    continue;
                }
                String proposed = r.get("proposed").asText().trim().toLowerCase();
                String existing = r.get("existingValue").asText().trim().toLowerCase();
                if (!proposed.isBlank() && !existing.isBlank()) {
                    reuse.put(proposed, existing);
                }
            }
        } catch (Exception e) {
            methodObserver.noticeError("jsonParse", e, Handling.SWALLOWED);
            // A malformed resolution degrades to "mint everything new" -- never gates.
            return Map.of();
        }
        return reuse;
    }

    // ----- parent rank descriptions -----

    /**
     * The ranks to describe in the background: the parent ranks the catalogue does not hold yet, saved as placeholders,
     * and every rank of the lineage it holds that still has the placeholder, the identified rank included, which heal
     * here. A new identified rank is saved with the model's own description and is never queued. One read per rank kind.
     * A stored rank that breaks its own rules is counted at WARN and queued: the worker skips it.
     */
    private Set<InsectRankName> ranksToDescribe(TaxonomicClassification taxonomy, InsectRankName identified) {
        MethodObserver methodObserver = observer.forMethod("ranksToDescribe");
        Set<InsectRankName> toDescribe = new LinkedHashSet<InsectRankName>();
        if (taxonomy.genus() != null) {
            InsectGenusName genusName = InsectGenusName.of(
                    NamedValues.value(taxonomy.genus()).toLowerCase(Locale.ROOT));
            Optional<Boolean> placeholder = insectQuery.genera().getByName(genusName)
                    .filter(methodObserver.validState(Level.WARN, (c, info) -> c.namedEntity(info, "genusInfo")))
                    .map(info -> info.description().isPlaceholderText());
            if (toDescribe(placeholder, genusName.equals(identified))) {
                toDescribe.add(genusName);
            }
        }
        if (taxonomy.family() != null) {
            InsectFamilyName familyName = InsectFamilyName.of(
                    NamedValues.value(taxonomy.family()).toLowerCase(Locale.ROOT));
            Optional<Boolean> placeholder = insectQuery.families().getByName(familyName)
                    .filter(methodObserver.validState(Level.WARN, (c, info) -> c.namedEntity(info, "familyInfo")))
                    .map(info -> info.description().isPlaceholderText());
            if (toDescribe(placeholder, familyName.equals(identified))) {
                toDescribe.add(familyName);
            }
        }
        InsectOrderName orderName = InsectOrderName.of(
                NamedValues.value(taxonomy.order()).toLowerCase(Locale.ROOT));
        Optional<Boolean> placeholder = insectQuery.orders().getByName(orderName)
                .filter(methodObserver.validState(Level.WARN, (c, info) -> c.namedEntity(info, "orderInfo")))
                .map(info -> info.description().isPlaceholderText());
        if (toDescribe(placeholder, orderName.equals(identified))) {
            toDescribe.add(orderName);
        }
        return toDescribe;
    }

    /**
     * Whether a rank is described in the background, from whether its stored row holds the placeholder (empty when the
     * catalogue holds no valid row of it): a catalogued placeholder always is; a rank new to the catalogue is when it
     * is a parent, saved with the placeholder, and never when it is the identified rank, saved with the model's text.
     */
    private static boolean toDescribe(Optional<Boolean> placeholder, boolean identified) {
        return placeholder.orElse(!identified);
    }

    // ----- feature resolution -----

    private record RankFeatures(InsectRankName rankName, List<String> featureValues) {
    }

    private record FeatureResolution(
            List<InsectFeature> newFeatures,
            List<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>> assignments
    ) {
    }

    /**
     * Resolves each proposed/described feature value to an {@link InsectFeatureId} and builds
     * its rank assignment. When {@code reuse} maps a normalized value to an existing feature
     * value present in the catalog, that value contributes <b>no</b> new {@link InsectFeature}
     * — its assignment points at the existing id. Everything else mints a fresh feature, deduped
     * within the call by {@code createdFeatures}. A feature is assigned to a rank once: a value or a
     * feature the rank already {@code carried}, or one assigned earlier in the call, gets no assignment.
     */
    private static FeatureResolution resolveFeatures(List<RankFeatures> allRankFeatures,
                                                     Map<String, String> reuse,
                                                     Map<String, InsectFeatureId> existingByValue,
                                                     InsectEntityCollections.AssignedFeatureCollection carried) {
        List<InsectFeature> newFeatures = new ArrayList<InsectFeature>();
        List<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>> assignments =
                new ArrayList<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>>();
        // Track features we've already created in this invocation
        Map<String, InsectFeatureId> createdFeatures = new HashMap<String, InsectFeatureId>();
        // a feature is assigned to a rank once: two values the model resolved to one feature are assigned once
        Set<InsectFeatureId> assignedHere = new HashSet<InsectFeatureId>();

        for (RankFeatures rankFeatures : allRankFeatures) {
            int ordinal = 0;
            // the values left to assign: trimmed, lowercased, blanks, repeats and the rank's own features dropped
            for (String normalized : carried.toAssign(rankFeatures.rankName(), rankFeatures.featureValues())) {

                InsectFeatureId featureId;
                String reuseTarget = reuse.get(normalized);
                if (reuseTarget != null && existingByValue.containsKey(reuseTarget)) {
                    // The model resolved this proposed value to an existing feature: reuse its
                    // id, mint no new feature. The assignment still links this rank to it.
                    featureId = existingByValue.get(reuseTarget);
                } else if (createdFeatures.containsKey(normalized)) {
                    featureId = createdFeatures.get(normalized);
                } else {
                    featureId = InsectFeatureId.create();
                    newFeatures.add(InsectFeature.of(featureId, normalized));
                    createdFeatures.put(normalized, featureId);
                }

                if (carried.carries(rankFeatures.rankName(), featureId) || !assignedHere.add(featureId)) continue;
                assignments.add(OrganismFeatureAssignment.of(
                        InsectFeatureAssignmentId.create(),
                        featureId, rankFeatures.rankName(), ordinal++));
            }
        }

        return new FeatureResolution(List.copyOf(newFeatures), List.copyOf(assignments));
    }

    // ----- citation creation -----

    /**
     * {@code ref} as the citation of the rank {@code rankName}, named {@code <source id>-<rank slug>}: the one scheme
     * both the identification path and {@link #pageCitation} use, so they never drift.
     */
    private static OnlineSource rankCitation(EntityName rankName, AuthorityReference ref) {
        String rankSlug = NamedValues.value(rankName);
        return new OnlineSource(CitationName.of(ref.source().id() + "-" + rankSlug), ref,
                StringUtils.capitalize(rankSlug) + " -- " + ref.source().displayName(), null, null, null);
    }

    /**
     * The rank's EOL citation as the identification path names it ({@code eol-<rank slug>}) when no citation holds that
     * name or the one that does cites this page; otherwise, since a citation is written once and that name already
     * cites another EOL page, {@code eol-<rank slug>-<page id>}, so this page is cited too. One read of the library.
     */
    @Override
    public OnlineSource pageCitation(EntityRef landed, EolPlacement placement) {
        MethodObserver methodObserver = observer.forMethod("pageCitation");
        methodObserver.arguments(i -> i
                .valueObject(landed, "landed")
                .whenNotNull(landed, c -> c.isTrue(INSECTS_DOMAIN.equals(landed.domain()), "landedHere"))
                .readModel(placement, "placement")
                .whenNotNull(placement, c -> c
                        .isTrue(placement.isPlaced(), "pagePlaced")
                        .whenNotNull(placement.placed(), d -> d.namedValue(placement.placed().pageId(), "pageId"))))
                .throwWhenInvalid();
        EolPageId pageId = placement.placed().pageId();
        AuthorityReference page = new AuthorityReference(Eol.SOURCE, Eol.deepLink(pageId));
        OnlineSource citation = rankCitation(landed.name(), page);
        @Nullable Citation stored = citationQuery.getByName(citation.name()).orElse(null);
        // a stored citation that breaks its own rules is counted; one without an address cites no page of ours
        methodObserver.state(s -> s
                .namedEntityOrNull(stored, "storedCitation"))
                .observe(Level.WARN);
        boolean nameFree = stored == null || stored.authorityReference() != null
                && page.url().equals(stored.authorityReference().url());
        methodObserver.state(s -> s
                .isTrue(nameFree, "rankCitationNameFree"))
                .observe(Level.INFO);
        if (nameFree) {
            return citation;
        }
        return new OnlineSource(CitationName.of(NamedValues.value(citation.name()) + "-" + NamedValues.value(pageId)),
                page, citation.title(), null, null, null);
    }

    /**
     * Each rank's references as citations, in order. One that cannot be built is noticed and left out, and so is a
     * reference that breaks its own rules; a missing argument is counted at WARN and nothing is cited.
     */
    private static List<RankCitation> visionCitations(Map<InsectRankName, Set<AuthorityReference>> authorityRefs) {
        MethodObserver methodObserver = observer.forMethod("visionCitations");
        if (methodObserver.arguments(i -> i
                .notNull(authorityRefs, "authorityRefs")
                .whenNotNull(authorityRefs, c -> c.noNullElements(authorityRefs.values(), "authorityRefs")))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of();
        }
        List<RankCitation> citations = new ArrayList<RankCitation>();
        for (Map.Entry<InsectRankName, Set<AuthorityReference>> entry : authorityRefs.entrySet()) {
            EntityName rankName = (EntityName) entry.getKey();
            List<AuthorityReference> refs = entry.getValue().stream()
                    .filter(methodObserver.validArguments(Level.WARN, (i, ref) -> i.valueObject(ref, "authorityRefs")))
                    .toList();
            for (AuthorityReference ref : refs) {
                try {
                    citations.add(new RankCitation(new EntityRef(INSECTS_DOMAIN, rankName),
                            rankCitation(rankName, ref), VISION_NOTE));
                } catch (Exception e) {
                    // degraded: the identification goes on without this citation
                    methodObserver.noticeError("citationBuild", e, Handling.SWALLOWED);
                }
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

    // ----- EOL's pages -----

    /**
     * The EOL page of each order, family, genus and species step of the lineage {@code placement} placed, by the name
     * the catalogue keeps that rank under for {@code taxonomy}: a step whose name slugs to another name (EOL placed the
     * rank elsewhere than the taxonomy names it) or that has no page gives none. Empty when nothing was placed.
     */
    private static Map<InsectRankName, EolPageId> pagesOf(@Nullable EolPlacement placement,
                                                          TaxonomicClassification taxonomy) {
        Map<InsectRankName, EolPageId> pages = new LinkedHashMap<InsectRankName, EolPageId>();
        if (placement == null || !placement.isPlaced()) {
            return pages;
        }
        for (EolLineage.Step step : placement.lineage().steps()) {
            String word = step.rank() == null ? null : NamedValues.value(step.rank()).toUpperCase(Locale.ROOT);
            if (step.pageId() == null || word == null || !RANK_LEVELS.contains(word)) {
                continue;
            }
            @Nullable InsectRankName name = identifiedName(word, taxonomy);
            if (name != null && NamedValues.value((EntityName) name).equals(slugOf(step.canonicalName()))) {
                pages.put(name, step.pageId());
            }
        }
        return pages;
    }

    /** {@code pages} without the identified rank's: the pages of the parent ranks above it. */
    private static Map<InsectRankName, EolPageId> parentPages(Map<InsectRankName, EolPageId> pages,
                                                              InsectRankName identified) {
        Map<InsectRankName, EolPageId> parents = new LinkedHashMap<InsectRankName, EolPageId>(pages);
        parents.remove(identified);
        return parents;
    }

    /**
     * The page of {@code identified} and of each rank above it, from {@code pages}, as the reference each is cited by. A
     * rank {@code pages} has no page for is cited from none.
     */
    private static Map<InsectRankName, Set<AuthorityReference>> eolReferences(
            Map<InsectRankName, EolPageId> pages, InsectRankName identified) {
        Map<InsectRankName, Set<AuthorityReference>> references = new LinkedHashMap<InsectRankName, Set<AuthorityReference>>();
        pages.forEach((name, page) -> {
            if (name.rank().compareTo(identified.rank()) <= 0) {
                references.put(name, Set.of(new AuthorityReference(Eol.SOURCE, Eol.deepLink(page))));
            }
        });
        return references;
    }

    // ----- the identified rank -----

    /**
     * The catalog entity for the rank the model identified, named from the returned taxonomy rather than from a
     * slug the model writes, so its name rules ({@code nameIsGenusAndEpithet}, {@code nameIsSlugOf<Rank>}) always
     * hold. A taxonomy missing a part the rank's name needs is refused before the name is built. The rank holds its
     * EOL page from {@code pages}, by its name; none when {@code pages} has none for it.
     */
    private static IdentifiedRankEntity buildIdentifiedEntity(
            String rank, Description description, Set<CommonName> commonNames,
            @Nullable String sightingNotes, TaxonomicClassification taxonomy, Map<InsectRankName, EolPageId> pages) {
        MethodObserver methodObserver = observer.forMethod("buildIdentifiedEntity");
        methodObserver.state(s -> s
                .isTrue(rank != null && ProposedAnswer.IDENTIFIABLE_RANKS.contains(rank), "identifiableRank"))
                .throwWhenInvalid();
        TaxonomySlugs slugs = new TaxonomySlugs(taxonomy);
        return switch (rank) {
            case "SPECIES" -> {
                methodObserver.state(s -> s
                        .namedValue(taxonomy.genus(), "genus")
                        .namedValue(taxonomy.species(), "species"))
                        .throwWhenInvalid();
                InsectSpeciesName species = InsectSpeciesName.of(slugs.binomialSlug());
                yield new IdentifiedRankEntity.Species(new InsectSpeciesInfo(
                        species, slugs.genusName(), taxonomy.species(), description,
                        commonNames, sightingNotes,
                        null, null, null, null, null, null, null, null, pages.get(species)));
            }
            case "GENUS" -> {
                methodObserver.state(s -> s
                        .namedValue(taxonomy.genus(), "genus")
                        .namedValue(taxonomy.family(), "family"))
                        .throwWhenInvalid();
                yield new IdentifiedRankEntity.Genus(new InsectGenusInfo(
                        slugs.genusName(), slugs.familyName(), taxonomy.genus(), description,
                        commonNames, null, pages.get(slugs.genusName())));
            }
            case "FAMILY" -> {
                methodObserver.state(s -> s
                        .namedValue(taxonomy.family(), "family")
                        .namedValue(taxonomy.order(), "order"))
                        .throwWhenInvalid();
                yield new IdentifiedRankEntity.Family(new InsectFamilyInfo(
                        slugs.familyName(), slugs.orderName(), taxonomy.family(), description,
                        commonNames, null, pages.get(slugs.familyName())));
            }
            default -> {
                methodObserver.state(s -> s
                        .namedValue(taxonomy.order(), "order"))
                        .throwWhenInvalid();
                yield new IdentifiedRankEntity.Order(new InsectOrderInfo(
                        slugs.orderName(), taxonomy.order(), description,
                        commonNames, null, pages.get(slugs.orderName())));
            }
        };
    }

    /**
     * The returned taxonomy seen through the taxonomy kernel's Linnaean contracts, so each rank's name is that
     * kernel's slug of it: the same slugs the catalog records' name rules check against.
     */
    private record TaxonomySlugs(TaxonomicClassification taxonomy)
            implements LinnaeanOrder, LinnaeanFamily<InsectOrderName>, LinnaeanGenus<InsectFamilyName>,
            LinnaeanSpecies<InsectGenusName> {

        @Override
        public TaxonomicOrder order() {
            return taxonomy.order();
        }

        @Override
        public TaxonomicFamily family() {
            return taxonomy.family();
        }

        @Override
        public TaxonomicGenus genus() {
            return taxonomy.genus();
        }

        @Override
        public TaxonomicSpecies species() {
            return taxonomy.species();
        }

        @Override
        public InsectOrderName orderName() {
            return InsectOrderName.of(orderSlug());
        }

        @Override
        public InsectFamilyName familyName() {
            return InsectFamilyName.of(familySlug());
        }

        @Override
        public InsectGenusName genusName() {
            return InsectGenusName.of(genusSlug());
        }
    }
}
