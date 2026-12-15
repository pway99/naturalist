package com.naturalist.insects;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.authority.AuthorityContent;
import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.AuthoritySource;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.ExternalAuthority;
import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.FileName;
import com.naturalist.data.SuppressRepeatedSelect;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.WebAddress;
import com.naturalist.featuresearch.FeatureSearch;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.FollowUpTurn;
import com.naturalist.identification.IdentificationReceiver;
import com.naturalist.identification.PlacedAnswer;
import com.naturalist.identification.ProposedAnswer;
import com.naturalist.identification.RankDescription;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.identification.ReceiverExtras;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.library.CitationAttribution;
import com.naturalist.library.LibraryCommand;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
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
import com.naturalist.textgeneration.TextGenerationService;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.ArrayList;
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
 * Keeps the identifications the shared pipeline routes to insects: the answers EOL places under Insecta (or, when
 * EOL cannot place, the ones the model called Insecta). It is the old insects identification command's catalogue,
 * moved: authority enrichment (best-effort) → parent rank descriptions → feature resolution → citation creation in
 * {@link #prepare}, then the transactional catalog write in {@link #commit}. Every external call finishes in
 * {@code prepare}; the transaction does pure DB writes.
 *
 * <p>The catalogue uses the model's names until the EOL identification design's step 3 places ranks from EOL's
 * lineage. Authority lookups enrich with citations and grounded descriptions but never gate: the model's answer
 * decides the identified rank.
 *
 * <p>Its follow-up turn is the feature reuse: each proposed feature that resembles features already in the
 * catalogue goes back to the model with those candidates, and the model answers which to reuse.
 */
@DomainService
class InsectIdentificationReceiver implements IdentificationReceiver<CatalogIdentification> {

    /** The image space insect photos are kept in. */
    static final String SPACE = "insects";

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

    private static final Observer observer = Observer.forClass(InsectIdentificationReceiver.class);

    private final ExternalAuthority externalAuthority;
    private final LibraryCommand libraryCommand;
    private final InsectQuery insectQuery;
    // Surfaces similar existing features for the follow-up reuse-or-new resolution.
    private final FeatureSearch<InsectFeatureId> featureSearch;
    private final RankDescriptionWriter rankDescriptionWriter;
    private final InsectCatalogIdentificationTransaction transaction;

    InsectIdentificationReceiver(TextGenerationService textGenerationService,
                                 ExternalAuthority externalAuthority,
                                 LibraryCommand libraryCommand,
                                 InsectQuery insectQuery,
                                 FeatureSearch<InsectFeatureId> featureSearch,
                                 InsectCatalogIdentificationTransaction transaction) {
        Objects.requireNonNull(textGenerationService, "textGenerationService");
        Objects.requireNonNull(externalAuthority, "externalAuthority");
        Objects.requireNonNull(libraryCommand, "libraryCommand");
        Objects.requireNonNull(insectQuery, "insectQuery");
        Objects.requireNonNull(featureSearch, "featureSearch");
        Objects.requireNonNull(transaction, "transaction");
        this.rankDescriptionWriter = new RankDescriptionWriter(textGenerationService);
        this.externalAuthority = externalAuthority;
        this.libraryCommand = libraryCommand;
        this.insectQuery = insectQuery;
        this.featureSearch = featureSearch;
        this.transaction = transaction;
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

    @Override
    public String space() {
        return SPACE;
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
     * Enrichment, parent rank descriptions, feature resolution and citations, outside any transaction; the catalog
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
        IdentifiedRankEntity identifiedEntity = buildIdentifiedEntity(proposed.identifiedRank(),
                proposed.description(), proposed.commonName(), proposed.sightingNotes(), taxonomy);
        InsectRankName rankName = identifiedEntity.rankName();

        // 2. AUTHORITY ENRICHMENT -- best-effort, never gates
        Map<InsectRankName, Set<AuthorityReference>> authorityRefs = collectAuthorityRefs(rankName, taxonomy);
        // the model's suggested page is best-effort: a malformed address is counted and left out
        WebAddress referenceUrl = proposed.referenceUrl();
        if (referenceUrl != null && !methodObserver.state(s -> s
                .webAddress(referenceUrl, "referenceUrl"))
                .observe(Level.WARN)
                .isNotValid()) {
            authorityRefs.putIfAbsent(rankName, Set.of(
                    new AuthorityReference(VISION_SUGGESTED, referenceUrl)));
        }

        // 3. PARENT RANK DESCRIPTIONS -- external calls, only for new ranks
        Map<InsectRankName, RankDescription> parentDescriptions = describeNewParentRanks(taxonomy);

        // 4. FEATURE RESOLUTION -- queries only; the reuse the model chose in the follow-up turn, if it ran
        List<RankFeatures> combined = new ArrayList<RankFeatures>();
        combined.add(new RankFeatures(rankName, proposed.features()));
        parentDescriptions.forEach((name, written) -> combined.add(new RankFeatures(name, written.features())));
        Map<String, String> reuse = followUpReplyJson == null ? Map.of() : parseResolution(followUpReplyJson);
        Map<String, InsectFeatureId> candidateIds = reuse.isEmpty() ? Map.of() : candidateIds(proposed);
        FeatureResolution featureResolution = resolveFeatures(combined, reuse, candidateIds);

        // 5. CITATION PREPARATION + LIBRARY WRITES -- cross-domain, best-effort
        writeCitations(authorityRefs);

        // 6. THE CATALOG WRITE, PREPARED -- a kept photo is already in the insects space; a name-only
        // identification keeps no photo, so it builds no observation or image
        @Nullable FileName storedFile = answer.storedFile();
        @Nullable OrganismImage<InsectImageId, InsectObservationId, InsectRankName> insectImage = null;
        @Nullable OrganismObservation<InsectObservationId, InsectRankName> observation = null;
        if (storedFile != null) {
            InsectObservationId observationId = InsectObservationId.create();
            insectImage = new OrganismImage<InsectImageId, InsectObservationId, InsectRankName>(
                    InsectImageId.create(), rankName, Instant.now(), storedFile, observationId);
            observation = new OrganismObservation<InsectObservationId, InsectRankName>(
                    observationId, answer.naturalist(), rankName, answer.observedOn(),
                    StringUtils.defaultIfBlank(answer.notes(), null),
                    answer.location(),
                    answer.area(),
                    proposed.toIdentification());
        }
        Map<InsectRankName, Description> descriptionMap = new HashMap<InsectRankName, Description>();
        parentDescriptions.forEach((name, written) -> descriptionMap.put(name, written.description()));

        return new CatalogIdentification(
                identifiedEntity, taxonomy,
                insectImage, observation,
                featureResolution.newFeatures(), featureResolution.assignments(),
                descriptionMap);
    }

    /** Writes the prepared catalogue in one insects transaction; returns the identified rank. */
    @Override
    public EntityRef commit(CatalogIdentification prepared) {
        observer.arguments("commit", i -> i
                .aggregate(prepared, "prepared"))
                .throwWhenInvalid();
        transaction.execute(prepared);
        return new EntityRef(INSECTS_DOMAIN, (EntityName) prepared.identifiedEntity().rankName());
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
                new LinkedHashMap<String, List<FeatureSearch.FeatureMatch<InsectFeatureId>>>();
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

    // ----- authority enrichment (best-effort) -----

    private Map<InsectRankName, Set<AuthorityReference>> collectAuthorityRefs(
            InsectRankName identifiedRank, TaxonomicClassification taxonomy) {
        Map<InsectRankName, Set<AuthorityReference>> refs = new LinkedHashMap<InsectRankName, Set<AuthorityReference>>();

        tryCollectRef(identifiedRank, refs);

        if (identifiedRank instanceof InsectSpeciesName && taxonomy.genus() != null) {
            tryCollectRef(InsectGenusName.of(
                    NamedValues.value(taxonomy.genus()).toLowerCase(Locale.ROOT)), refs);
        }
        if ((identifiedRank instanceof InsectSpeciesName
                || identifiedRank instanceof InsectGenusName)
                && taxonomy.family() != null) {
            InsectFamilyName familyName = InsectFamilyName.of(
                    NamedValues.value(taxonomy.family()).toLowerCase(Locale.ROOT));
            if (!refs.containsKey(familyName)) tryCollectRef(familyName, refs);
        }
        if (!(identifiedRank instanceof InsectOrderName)) {
            InsectOrderName orderName = InsectOrderName.of(
                    NamedValues.value(taxonomy.order()).toLowerCase(Locale.ROOT));
            if (!refs.containsKey(orderName)) tryCollectRef(orderName, refs);
        }

        return refs;
    }

    private void tryCollectRef(InsectRankName rankName,
                               Map<InsectRankName, Set<AuthorityReference>> refs) {
        try {
            Set<AuthorityReference> found = externalAuthority.lookup((EntityName) rankName);
            if (!found.isEmpty()) refs.put(rankName, found);
        } catch (Exception e) {
            observer.noticeError("tryCollectRef", "authorityLookup", e, Handling.SWALLOWED);
            // best-effort — identification proceeds without this reference
        }
    }

    // ----- parent rank descriptions -----

    private Map<InsectRankName, RankDescription> describeNewParentRanks(TaxonomicClassification taxonomy) {
        Map<InsectRankName, RankDescription> descriptions = new LinkedHashMap<InsectRankName, RankDescription>();

        // Check each parent rank -- only describe it if it doesn't already exist
        if (taxonomy.genus() != null) {
            InsectGenusName genusName = InsectGenusName.of(
                    NamedValues.value(taxonomy.genus()).toLowerCase(Locale.ROOT));
            describeIfNew(genusName, NamedValues.value(taxonomy.genus()), descriptions);
        }
        if (taxonomy.family() != null) {
            InsectFamilyName familyName = InsectFamilyName.of(
                    NamedValues.value(taxonomy.family()).toLowerCase(Locale.ROOT));
            describeIfNew(familyName, NamedValues.value(taxonomy.family()), descriptions);
        }
        InsectOrderName orderName = InsectOrderName.of(
                NamedValues.value(taxonomy.order()).toLowerCase(Locale.ROOT));
        describeIfNew(orderName, NamedValues.value(taxonomy.order()), descriptions);

        return descriptions;
    }

    @SuppressRepeatedSelect(reason = "Checks before spending on the model; the transaction checks again because "
            + "a concurrent identify may have added the rank meanwhile.")
    private void describeIfNew(InsectRankName rankName, String displayName,
                               Map<InsectRankName, RankDescription> descriptions) {
        // Check existence by querying the appropriate rank
        boolean exists = switch (rankName) {
            case InsectOrderName n -> insectQuery.orders().getByName(n).isPresent();
            case InsectFamilyName n -> insectQuery.families().getByName(n).isPresent();
            case InsectGenusName n -> insectQuery.genera().getByName(n).isPresent();
            default -> true; // species/subspecies not parent ranks
        };
        if (exists) return;

        try {
            Set<AuthorityReference> refs = externalAuthority.lookup((EntityName) rankName);
            if (refs.isEmpty()) {
                descriptions.put(rankName, placeholder());
                return;
            }
            AuthorityReference ref = refs.iterator().next();
            AuthorityContent content = externalAuthority.fetchContent(ref);
            descriptions.put(rankName, rankDescriptionWriter.describe(displayName, EXPERT_WORD, content.content(), null));
        } catch (Exception e) {
            observer.noticeError("describeIfNew", "authorityEnrich", e, Handling.SWALLOWED);
            descriptions.put(rankName, placeholder());
        }
    }

    /** The placeholder description and no features, for a new rank no authority has content for. */
    private static RankDescription placeholder() {
        return new RankDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION, List.of(), null, Boolean.TRUE);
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
     * within the call by {@code createdFeatures}.
     */
    private static FeatureResolution resolveFeatures(List<RankFeatures> allRankFeatures,
                                                     Map<String, String> reuse,
                                                     Map<String, InsectFeatureId> existingByValue) {
        List<InsectFeature> newFeatures = new ArrayList<InsectFeature>();
        List<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>> assignments =
                new ArrayList<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>>();
        // Track features we've already created in this invocation
        Map<String, InsectFeatureId> createdFeatures = new HashMap<String, InsectFeatureId>();

        for (RankFeatures rankFeatures : allRankFeatures) {
            int ordinal = 0;
            for (String value : rankFeatures.featureValues()) {
                String normalized = value.trim().toLowerCase();
                if (normalized.isBlank()) continue;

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

                assignments.add(OrganismFeatureAssignment.of(
                        InsectFeatureAssignmentId.create(),
                        featureId, rankFeatures.rankName(), ordinal++));
            }
        }

        return new FeatureResolution(List.copyOf(newFeatures), List.copyOf(assignments));
    }

    // ----- citation creation -----

    @SuppressRepeatedSelect(reason = "Each citation attributes in its own transaction, so one failure leaves the "
            + "others standing.")
    private void writeCitations(Map<InsectRankName, Set<AuthorityReference>> authorityRefs) {
        for (Map.Entry<InsectRankName, Set<AuthorityReference>> entry : authorityRefs.entrySet()) {
            InsectRankName rankName = entry.getKey();
            for (AuthorityReference ref : entry.getValue()) {
                try {
                    String citationSlug = ref.source().id() + "-" + rankName.value();
                    CitationName citationName = CitationName.of(citationSlug);
                    String title = StringUtils.capitalize(rankName.value()) + " -- " + ref.source().displayName();
                    OnlineSource citation = new OnlineSource(
                            citationName, ref, title, null, null, null);
                    CitationAttribution attribution = new CitationAttribution(
                            citation,
                            new EntityRef(INSECTS_DOMAIN, (EntityName) rankName),
                            "Identified via vision");
                    // Idempotency for both the citation and its association to the
                    // rank is the library domain's own responsibility (see
                    // CitationAttributionTransaction) -- no constraint exception is
                    // expected here, so none is caught.
                    libraryCommand.attributeCitation(attribution);
                } catch (Exception e) {
                    observer.noticeError("writeCitations", "citationAttribute", e, Handling.SWALLOWED);
                    // Degraded -- deliberately swallowed: attributeCitation runs as its
                    // own library-owned transaction that commits or rolls back
                    // independently, and the insect transaction has not started yet.
                    // A genuine failure in the library write leaves the identification
                    // to proceed without this citation rather than aborting or
                    // corrupting anything.
                }
            }
        }
    }

    // ----- the identified rank -----

    /**
     * The catalog entity for the rank the model identified, named from the returned taxonomy rather than from a
     * slug the model writes, so its name rules ({@code nameIsGenusAndEpithet}, {@code nameIsSlugOf<Rank>}) always
     * hold. A taxonomy missing a part the rank's name needs is refused before the name is built.
     */
    private static IdentifiedRankEntity buildIdentifiedEntity(
            String rank, Description description, String commonName,
            @Nullable String sightingNotes, TaxonomicClassification taxonomy) {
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
                yield new IdentifiedRankEntity.Species(new InsectSpeciesInfo(
                        InsectSpeciesName.of(slugs.binomialSlug()), slugs.genusName(), taxonomy.species(), description,
                        Set.of(CommonName.of(commonName)), sightingNotes,
                        null, null, null, null, null, null, null, null));
            }
            case "GENUS" -> {
                methodObserver.state(s -> s
                        .namedValue(taxonomy.genus(), "genus")
                        .namedValue(taxonomy.family(), "family"))
                        .throwWhenInvalid();
                yield new IdentifiedRankEntity.Genus(new InsectGenusInfo(
                        slugs.genusName(), slugs.familyName(), taxonomy.genus(), description,
                        Set.of(CommonName.of(commonName)), null));
            }
            case "FAMILY" -> {
                methodObserver.state(s -> s
                        .namedValue(taxonomy.family(), "family")
                        .namedValue(taxonomy.order(), "order"))
                        .throwWhenInvalid();
                yield new IdentifiedRankEntity.Family(new InsectFamilyInfo(
                        slugs.familyName(), slugs.orderName(), taxonomy.family(), description,
                        Set.of(CommonName.of(commonName)), null));
            }
            default -> {
                methodObserver.state(s -> s
                        .namedValue(taxonomy.order(), "order"))
                        .throwWhenInvalid();
                yield new IdentifiedRankEntity.Order(new InsectOrderInfo(
                        slugs.orderName(), taxonomy.order(), description,
                        Set.of(CommonName.of(commonName)), null));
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
