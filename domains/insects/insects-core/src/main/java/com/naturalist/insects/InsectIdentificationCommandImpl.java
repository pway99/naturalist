package com.naturalist.insects;

import com.naturalist.data.SuppressRepeatedSelect;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.authority.AuthorityContent;
import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.AuthoritySource;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.ExternalAuthority;
import com.naturalist.authority.OnlineSource;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.WebAddress;
import com.naturalist.ddd.EntityName;
import com.naturalist.data.FileName;
import com.naturalist.featuresearch.FeatureSearch;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.resilience.Bulkhead;
import com.naturalist.resilience.BulkheadFullException;
import com.naturalist.resilience.RateLimitExceededException;
import com.naturalist.resilience.RateLimiter;
import com.naturalist.resilience.Resilience;
import com.naturalist.usage.BudgetExceededException;
import com.naturalist.usage.IdentificationBudget;
import com.naturalist.library.CitationAttribution;
import com.naturalist.library.LibraryCommand;
import com.naturalist.naturalist.NaturalistName;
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
import com.naturalist.vision.Image;
import com.naturalist.vision.ImageMetadata;
import com.naturalist.vision.ToolResult;
import com.naturalist.vision.ToolSchema;
import com.naturalist.vision.VisionExchange;
import com.naturalist.vision.VisionService;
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
import java.util.Set;
import java.util.stream.Collectors;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.observation.Identification;

/**
 * Orchestrates the full insect identification flow: storable check → rate gate → bulkhead →
 * store the upload → budget reservation → vision identification → authority enrichment
 * (best-effort) → parent rank enrichment → feature resolution → citation creation →
 * transactional persistence. All external calls (vision, authority lookup,
 * content fetch, text generation) complete before the transaction boundary.
 * The transaction does pure DB writes.
 *
 * <p>The {@code vision.identification} rate limit is acquired here, one
 * permit per identification call — not inside the vision adapter, and not
 * per vision turn — and strictly before {@link com.naturalist.usage.IdentificationBudget#reserve}
 * so a rate-rejected call never burns budget. The {@code vision.identification} bulkhead
 * then caps how many identifications run at once; its permit is held for the rest of the
 * call and released whether it returns or throws, and a full bulkhead also refuses before
 * any budget is reserved. All three gates surface as {@link IdentificationRefused} (api
 * vocabulary). The rate gate and the bulkhead run before the upload is stored, so a call they
 * refuse stores nothing; the budget reservation runs after the store, so a photo the store
 * refuses, or a full store-write bulkhead (refused {@code BUSY}), costs no identification; a
 * budget refusal or a failure at any later stage deletes the stored upload.
 *
 * <p>Before any gate, the observation's {@link GridCell} area is resolved from the claimed cell
 * or the upload's EXIF fix and the upload is stripped of its metadata; only the stripped upload
 * is stored and shown to vision. Vision is told the area as range context beside the typed
 * location; the observation records the typed location and the area apart.
 *
 * <p>Authority lookups enrich the identification with citations and
 * grounded descriptions but never gate it — the vision result is
 * authoritative for rank determination.
 */
@DomainService
class InsectIdentificationCommandImpl implements InsectCommand.IdentificationCommand {

    /** The resilience rate-limiter strategy gating one permit per identification. */
    public static final String RATE_STRATEGY = "vision.identification";

    /** The image-store space holding insect photos. */
    public static final String SPACE = "insects";

    private static final String TOOL_NAME = "propose_insect_species";
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final AuthoritySource VISION_SUGGESTED =
            new AuthoritySource("ref", "Suggested Reference");
    /** The ranks the model may identify, each one a case of buildIdentifiedEntity. */
    private static final Set<String> IDENTIFIABLE_RANKS = Set.of("SPECIES", "GENUS", "FAMILY", "ORDER");

    private static final Observer observer = Observer.forClass(InsectIdentificationCommandImpl.class);
    private final RateLimiter rateLimiter;
    private final Bulkhead bulkhead;
    private final IdentificationBudget budget;
    private final VisionService visionService;
    private final TextGenerationService textGenerationService;
    private final ExternalAuthority externalAuthority;
    private final LibraryCommand libraryCommand;
    private final InsectQuery insectQuery;
    // Surfaces similar existing features for the turn-2 reuse-or-new resolution.
    private final FeatureSearch<InsectFeatureId> featureSearch;
    private final ImageStore imageStore;
    private final InsectCatalogIdentificationTransaction transaction;

    InsectIdentificationCommandImpl(Resilience resilience,
                                    IdentificationBudget budget,
                                    VisionService visionService,
                                    TextGenerationService textGenerationService,
                                    ExternalAuthority externalAuthority,
                                    LibraryCommand libraryCommand,
                                    InsectQuery insectQuery,
                                    FeatureSearch<InsectFeatureId> featureSearch,
                                    ImageStore imageStore,
                                    InsectCatalogIdentificationTransaction transaction) {
        Objects.requireNonNull(resilience, "resilience");
        Objects.requireNonNull(budget, "budget");
        Objects.requireNonNull(visionService, "visionService");
        Objects.requireNonNull(textGenerationService, "textGenerationService");
        Objects.requireNonNull(externalAuthority, "externalAuthority");
        Objects.requireNonNull(libraryCommand, "libraryCommand");
        Objects.requireNonNull(insectQuery, "insectQuery");
        Objects.requireNonNull(featureSearch, "featureSearch");
        Objects.requireNonNull(imageStore, "imageStore");
        Objects.requireNonNull(transaction, "transaction");
        this.rateLimiter = resilience.rateLimiter(RATE_STRATEGY);
        this.bulkhead = resilience.bulkhead(RATE_STRATEGY);
        this.budget = budget;
        this.visionService = visionService;
        this.textGenerationService = textGenerationService;
        this.externalAuthority = externalAuthority;
        this.libraryCommand = libraryCommand;
        this.insectQuery = insectQuery;
        this.featureSearch = featureSearch;
        this.imageStore = imageStore;
        this.transaction = transaction;
    }

    /**
     * Identifies an insect from a photograph, enriches with authority
     * content and parent rank descriptions, resolves features, creates
     * citations, and persists everything atomically.
     *
     * <p>Authority lookups are best-effort enrichment — the vision result
     * determines the identified rank. All external calls complete before
     * the transaction boundary.
     *
     * @return the identified rank name for redirect
     */
    @Override
    public InsectRankName identify(ImageUpload upload, ImageMetadata metadata,
                                   NaturalistName naturalist,
                                   @Nullable String notes,
                                   @Nullable GridCell area) {
        MethodObserver methodObserver = observer.forMethod("identify");
        methodObserver.arguments(i -> i
                .valueObject(upload, "upload")
                .valueObject(metadata, "metadata")
                .entityName(naturalist, "naturalist")
                .maxLength(notes, OrganismObservation.MAX_NOTES_LENGTH, "notes")
                .valueObjectOrNull(area, "area"))
                .throwWhenInvalid();

        // The EXIF is read for the cell, then gone: neither the store nor vision sees the camera's
        // metadata. A strip can leave an upload that was not really an image with no image at all.
        GridCell observedArea = GridCell.resolve(area, upload);
        ImageUpload stripped = upload.withoutMetadata();
        methodObserver.state(s -> s.valueObject(stripped, "strippedUpload")).throwWhenInvalid();

        // 0. STORABLE -- a photo the store cannot use is refused before any rate, budget or vision spend.
        imageStore.requireStorable(stripped);

        // 0a. RATE GATE -- one permit per identification (not per vision turn); refuses
        // before any budget reservation or vision spend, so a rate-rejected call burns no
        // budget and stores nothing.
        try {
            rateLimiter.execute(() -> {
            });
        } catch (RateLimitExceededException rateLimited) {
            throw refusal(methodObserver, naturalist, "withinRate",
                    new IdentificationRefused(IdentificationRefused.Reason.RATE_LIMITED, null, null));
        }

        // 0b. BULKHEAD -- caps identifications in flight; a full bulkhead refuses before any
        // budget reservation or vision spend. The permit is held through stages 0c-6 and
        // released whether they return or throw.
        try {
            return bulkhead.execute(() -> reserveStoreAndCatalogue(methodObserver, stripped, metadata, naturalist, notes,
                    observedArea));
        } catch (BulkheadFullException full) {
            throw refusal(methodObserver, naturalist, "notBusy",
                    new IdentificationRefused(IdentificationRefused.Reason.BUSY, null, null));
        }
    }

    /**
     * Observes a refusal as a WARN violation named {@code check}, under {@code identify}'s method observer
     * (every refusal is a decision of the identification), and records who was refused --
     * the naturalist and nothing else -- through the budget seam, which writes one
     * {@code identification-refused} usage event for client relations. A usage event that fails to
     * write is counted and the refusal still stands. Returns {@code refused} for the caller to throw.
     */
    private IdentificationRefused refusal(MethodObserver methodObserver, NaturalistName naturalist, String check,
                                          IdentificationRefused refused) {
        methodObserver.refused(check).observe(Level.WARN);
        try {
            budget.refused(naturalist);
        } catch (RuntimeException e) {
            methodObserver.noticeError("usageEventInsert", e, Handling.SWALLOWED);
        }
        return refused;
    }

    /**
     * Stages 1-6: vision, enrichment, feature and citation resolution, catalog write. Vision is
     * told the typed location and the area together; the observation keeps them apart.
     */
    private InsectRankName catalogue(ImageUpload upload, ImageMetadata metadata,
                                     NaturalistName naturalist, @Nullable String notes,
                                     @Nullable GridCell area, FileName storedFileName) {
        MethodObserver methodObserver = observer.forMethod("catalogue");
        Image image = new Image(upload.bytes(), upload.mediaType(),
                new ImageMetadata(locationContext(metadata.location(), area), metadata.capturedAt()));

        // 1. VISION -- external call (turn 1 propose, optional turn 2 reuse-resolve)
        InsectIdentificationCommandImpl.VisionOutcome visionOutcome = identifyViaVision(image);
        InsectIdentificationResult visionResult = visionOutcome.proposed();
        IdentifiedRankEntity identifiedEntity = visionResult.identifiedEntity();
        TaxonomicClassification taxonomy = visionResult.taxonomy();
        methodObserver.state(s -> s
                .valueObject(taxonomy, "taxonomy")
                .valueObject(visionResult.identification(), "identification")
                .notNull(identifiedEntity, "identifiedEntity"))
                .throwWhenInvalid();
        InsectRankName rankName = identifiedEntity.rankName();

        // 2. AUTHORITY ENRICHMENT -- best-effort, never gates
        Map<InsectRankName, Set<AuthorityReference>> authorityRefs = collectAuthorityRefs(rankName, taxonomy);
        // the model's suggested page is best-effort: a malformed address is counted and left out
        WebAddress referenceUrl = visionResult.referenceUrl();
        if (referenceUrl != null && !methodObserver.state(s -> s
                .webAddress(referenceUrl, "referenceUrl"))
                .observe(Level.WARN)
                .isNotValid()) {
            authorityRefs.putIfAbsent(rankName, Set.of(
                    new AuthorityReference(VISION_SUGGESTED, referenceUrl)));
        }

        // 3. PARENT RANK ENRICHMENT -- external calls, only for new ranks
        Map<InsectRankName, InsectIdentificationCommandImpl.RankEnrichment> parentDescriptions = enrichParentRanks(taxonomy);
        ArrayList<InsectIdentificationCommandImpl.RankFeatures> parentFeatures = new ArrayList<RankFeatures>();
        parentDescriptions.forEach((rn, enrichment) ->
                parentFeatures.add(new RankFeatures(rn, enrichment.features())));

        // 4. FEATURE RESOLUTION -- queries only
        InsectIdentificationCommandImpl.RankFeatures identifiedRankFeatures = new RankFeatures(rankName, visionResult.features());
        ArrayList<InsectIdentificationCommandImpl.RankFeatures> combined = new ArrayList<RankFeatures>();
        combined.add(identifiedRankFeatures);
        combined.addAll(parentFeatures);
        InsectIdentificationCommandImpl.FeatureResolution featureResolution = resolveFeatures(combined, visionOutcome.reuse(), visionOutcome.candidateIds());

        // 5. CITATION PREPARATION + LIBRARY WRITES -- cross-domain, best-effort
        writeCitations(authorityRefs);

        // 6. INSECT TRANSACTION -- pure DB writes
        InsectObservationId observationId = InsectObservationId.create();
        Instant capturedAt = image.metadata().capturedAt() != null
                ? image.metadata().capturedAt() : Instant.now();

        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> insectImage = new OrganismImage<InsectImageId, InsectObservationId, InsectRankName>(
                InsectImageId.create(), rankName, Instant.now(),
                storedFileName, observationId);

        OrganismObservation<InsectObservationId, InsectRankName> observation = new OrganismObservation<InsectObservationId, InsectRankName>(
                observationId, naturalist, rankName, capturedAt,
                StringUtils.defaultIfBlank(notes, null),
                metadata.location(),
                area,
                visionResult.identification());

        HashMap<InsectRankName, Description> descriptionMap = new HashMap<InsectRankName, Description>();
        parentDescriptions.forEach((name, enrichment) ->
                descriptionMap.put(name, enrichment.description()));

        CatalogIdentification catalogId = new CatalogIdentification(
                identifiedEntity, taxonomy,
                insectImage, observation,
                featureResolution.newFeatures(), featureResolution.assignments(),
                descriptionMap);

        // Inside reserveStoreAndCatalogue's cleanup try: a refusal here deletes the stored upload.
        methodObserver.state(s -> s.aggregate(catalogId, "catalogIdentification")).throwWhenInvalid();
        transaction.execute(catalogId);

        return rankName;
    }

    // ----- vision identification -----

    /**
     * Turn 1's proposed identification plus the reuse decisions from turn 2. When no
     * proposed feature had a similar existing candidate, {@code reuse} is empty and turn 2
     * was skipped entirely — the byte-for-byte pre-reuse behavior.
     */
    private record VisionOutcome(InsectIdentificationResult proposed, Map<String, String> reuse,
                                 Map<String, InsectFeatureId> candidateIds) {
    }

    /**
     * Runs vision turn 1 (propose), searches each proposed feature value for similar
     * existing features, and — only when at least one value has candidates — runs turn 2
     * to let the model resolve each proposed value to an existing feature (reuse) or new.
     */
    private VisionOutcome identifyViaVision(Image image) {
        ToolSchema toolSchema = buildToolSchema();
        String systemPrompt = buildSystemPrompt(image.metadata().location());
        VisionExchange exchange = visionService.identify(image, toolSchema, systemPrompt);
        InsectIdentificationResult proposed = parseResult(exchange.result());

        // Similarity search over the proposed (turn-1) feature values, one corpus pass for them all.
        LinkedHashSet<String> normalized = proposed.features().stream()
                .map(value -> value.trim().toLowerCase())
                .filter(value -> !value.isBlank())
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        LinkedHashMap<String, List<String>> candidatesByProposed = new LinkedHashMap<String, List<String>>();
        HashMap<String, InsectFeatureId> candidateIds = new HashMap<String, InsectFeatureId>();
        featureSearch.findSimilarToEach(normalized, 5).forEach((value, matches) -> {
            if (!matches.isEmpty()) {
                candidatesByProposed.put(value, matches.stream().map(FeatureSearch.FeatureMatch::value).toList());
                matches.forEach(match -> candidateIds.putIfAbsent(match.value(), match.id()));
            }
        });

        // Turn 2 only when at least one proposed value has candidates; otherwise the
        // no-match path is exactly the old single-turn behavior.
        Map<String, String> reuse = Map.of();
        if (!candidatesByProposed.isEmpty()) {
            VisionExchange turn2 = exchange.respond(
                    buildCandidatesJson(candidatesByProposed), buildResolveToolSchema());
            reuse = parseResolution(turn2.result());
        }
        return new VisionOutcome(proposed, reuse, candidateIds);
    }

    /**
     * Serializes the proposed values that have candidates as the turn-2 tool result:
     * {@code {"features":[{"proposed":"<value>","candidates":["<existing value>",...]},...]}}.
     */
    private String buildCandidatesJson(Map<String, List<String>> candidatesByProposed) {
        ArrayList<Map<String, Object>> features = new ArrayList<Map<String, Object>>();
        candidatesByProposed.forEach((proposed, candidates) ->
                features.add(Map.of("proposed", proposed, "candidates", candidates)));
        try {
            return MAPPER.writeValueAsString(Map.of("features", features));
        } catch (Exception e) {
            observer.noticeError("buildCandidatesJson", "jsonSerialize", e, Handling.WRAPPED);
            throw new IllegalStateException("Failed to serialize feature candidates for turn 2", e);
        }
    }

    /**
     * The turn-2 tool: per proposed value, the model returns a decision to
     * {@code reuse} an existing feature (naming which) or mint a {@code new} one.
     */
    private ToolSchema buildResolveToolSchema() {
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
        return new ToolSchema("resolve_features",
                "Resolve each proposed feature to an existing feature (reuse) or a new one. "
                        + "Reuse an existing feature ONLY when it denotes the same trait; when in "
                        + "doubt, choose new.",
                schema);
    }

    /**
     * Parses the turn-2 resolution into {@code proposed-normalized-value → existing-value}
     * for {@code reuse} decisions only. Values the model marked {@code new} (or left without
     * an {@code existingValue}) are absent from the map, so they mint as before.
     */
    private Map<String, String> parseResolution(ToolResult result) {
        MethodObserver methodObserver = observer.forMethod("parseResolution");
        HashMap<String, String> reuse = new HashMap<String, String>();
        try {
            JsonNode node = MAPPER.readTree(result.argumentsJson());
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
        LinkedHashMap<InsectRankName, Set<AuthorityReference>> refs = new LinkedHashMap<InsectRankName, Set<AuthorityReference>>();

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

    private static final Description FALLBACK_DESCRIPTION = new Description(
            "Identified via vision -- description pending.",
            "Identified via vision -- description pending.",
            "Identified via vision -- description pending.",
            "Identified via vision -- description pending.");

    // ----- parent rank enrichment -----

    private record RankEnrichment(Description description, List<String> features) {
    }

    private Map<InsectRankName, RankEnrichment> enrichParentRanks(
            TaxonomicClassification taxonomy) {
        LinkedHashMap<InsectRankName, InsectIdentificationCommandImpl.RankEnrichment> enrichments = new LinkedHashMap<InsectRankName, RankEnrichment>();

        // Check each parent rank -- only enrich if it doesn't already exist
        if (taxonomy.genus() != null) {
            InsectGenusName genusName = InsectGenusName.of(
                    NamedValues.value(taxonomy.genus()).toLowerCase(Locale.ROOT));
            enrichIfNew(genusName, NamedValues.value(taxonomy.genus()), enrichments);
        }
        if (taxonomy.family() != null) {
            InsectFamilyName familyName = InsectFamilyName.of(
                    NamedValues.value(taxonomy.family()).toLowerCase(Locale.ROOT));
            enrichIfNew(familyName, NamedValues.value(taxonomy.family()), enrichments);
        }
        InsectOrderName orderName = InsectOrderName.of(
                NamedValues.value(taxonomy.order()).toLowerCase(Locale.ROOT));
        enrichIfNew(orderName, NamedValues.value(taxonomy.order()), enrichments);

        return enrichments;
    }

    @SuppressRepeatedSelect(reason = "Checks before spending on the model; the transaction checks again because "
            + "a concurrent identify may have added the rank meanwhile.")
    private void enrichIfNew(InsectRankName rankName, String displayName,
                             Map<InsectRankName, RankEnrichment> enrichments) {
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
                enrichments.put(rankName, new RankEnrichment(FALLBACK_DESCRIPTION, List.of()));
                return;
            }
            AuthorityReference ref = refs.iterator().next();
            AuthorityContent content = externalAuthority.fetchContent(ref);
            InsectIdentificationCommandImpl.RankEnrichment enrichment = generateEnrichment(displayName, content);
            enrichments.put(rankName, enrichment);
        } catch (Exception e) {
            observer.noticeError("enrichIfNew", "authorityEnrich", e, Handling.SWALLOWED);
            enrichments.put(rankName, new RankEnrichment(FALLBACK_DESCRIPTION, List.of()));
        }
    }

    private RankEnrichment generateEnrichment(String taxonName, AuthorityContent content) {
        String schema = """
                {
                  "type": "object",
                  "required": ["descriptionPreschool", "descriptionElementary",
                               "descriptionSecondary", "descriptionUniversity", "features"],
                  "properties": {
                    "descriptionPreschool":    { "type": "string", "description": "Durrell preschool-level description" },
                    "descriptionElementary":   { "type": "string", "description": "Durrell elementary-level description" },
                    "descriptionSecondary":    { "type": "string", "description": "Durrell secondary-level description" },
                    "descriptionUniversity":   { "type": "string", "description": "Durrell university-level description" },
                    "features":                { "type": "array", "items": { "type": "string" }, "description": "Diagnostic morphological features for this rank, ordered conspicuous to diagnostic" }
                  }
                }
                """;
        ToolSchema tool = new ToolSchema("describe_taxon",
                "Generate Durrell descriptions and diagnostic features for a taxon.", schema);
        String systemPrompt = """
                You are an expert entomologist. Given authoritative reference content about
                an insect taxon, produce four Durrell-level descriptions grounded in the
                provided content. Do not invent facts -- only reshape what the source says.
                Also extract the diagnostic morphological features that characterise this
                taxon, ordered from most conspicuous to most diagnostic.
                """;
        String userPrompt = "Taxon: " + taxonName + "\n\nAuthority content:\n" + content.content();

        ToolResult result = textGenerationService.generate(tool, systemPrompt, userPrompt);
        try {
            JsonNode node = MAPPER.readTree(result.argumentsJson());
            Description description = new Description(
                    node.get("descriptionPreschool").asText(),
                    node.get("descriptionElementary").asText(),
                    node.get("descriptionSecondary").asText(),
                    node.get("descriptionUniversity").asText());
            ArrayList<String> features = new ArrayList<String>();
            if (node.hasNonNull("features") && node.get("features").isArray()) {
                for (JsonNode f : node.get("features")) {
                    if (f.isTextual() && !f.asText().isBlank()) {
                        features.add(f.asText());
                    }
                }
            }
            return new RankEnrichment(description, List.copyOf(features));
        } catch (Exception e) {
            observer.noticeError("generateEnrichment", "jsonParse", e, Handling.SWALLOWED);
            return new RankEnrichment(FALLBACK_DESCRIPTION, List.of());
        }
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
     * Resolves each proposed/enriched feature value to an {@link InsectFeatureId} and builds
     * its rank assignment. When {@code reuse} maps a normalized value to an existing feature
     * value present in the catalog, that value contributes <b>no</b> new {@link InsectFeature}
     * — its assignment points at the existing id. Everything else mints a fresh feature, deduped
     * within the call by {@code createdFeatures}.
     */
    private FeatureResolution resolveFeatures(List<RankFeatures> allRankFeatures,
                                              Map<String, String> reuse,
                                              Map<String, InsectFeatureId> existingByValue) {
        ArrayList<InsectFeature> newFeatures = new ArrayList<InsectFeature>();
        ArrayList<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>> assignments = new ArrayList<OrganismFeatureAssignment<InsectFeatureAssignmentId, InsectFeatureId, InsectRankName>>();
        // Track features we've already created in this invocation
        HashMap<String, InsectFeatureId> createdFeatures = new HashMap<String, InsectFeatureId>();

        for (InsectIdentificationCommandImpl.RankFeatures rankFeatures : allRankFeatures) {
            int ordinal = 0;
            for (String value : rankFeatures.featureValues()) {
                String normalized = value.trim().toLowerCase();
                if (normalized.isBlank()) continue;

                InsectFeatureId featureId;
                String reuseTarget = reuse.get(normalized);
                if (reuseTarget != null && existingByValue.containsKey(reuseTarget)) {
                    // Model resolved this proposed value to an existing feature: reuse its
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

    private static final InsectsDomain INSECTS_DOMAIN = new InsectsDomain();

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
                    // Degraded -- deliberately still swallowed here, but for a
                    // different reason than before: attributeCitation runs as its
                    // own library-owned transaction that commits or rolls back
                    // independently, and the insect transaction below has not
                    // started yet. A genuine failure in the library write leaves
                    // the identification to proceed without this citation rather
                    // than aborting or corrupting anything -- this is the one place
                    // in this method where swallowing is defensible.
                }
            }
        }
    }

    // ----- tool schema + parsing (unchanged from Task 6) -----

    private ToolSchema buildToolSchema() {
        String schema = """
                {
                  "type": "object",
                  "required": ["identifiedRank", "order", "family", "commonName",
                               "descriptionPreschool", "descriptionElementary",
                               "descriptionSecondary", "descriptionUniversity",
                               "guilds", "beneficial", "confidence", "evidence", "features"],
                  "properties": {
                    "identifiedRank":          { "type": "string", "enum": ["ORDER", "FAMILY", "GENUS", "SPECIES"], "description": "The most specific Linnaean rank you can confidently identify" },
                    "order":                   { "type": "string", "description": "Taxonomic order, e.g. Lepidoptera" },
                    "family":                  { "type": "string", "description": "Taxonomic family, e.g. Papilionidae. Required for FAMILY, GENUS, and SPECIES ranks." },
                    "genus":                   { "type": ["string", "null"], "description": "Taxonomic genus, e.g. Battus. Required for GENUS and SPECIES ranks, null otherwise." },
                    "species":                 { "type": ["string", "null"], "description": "Species epithet, e.g. philenor. Required for SPECIES rank, null otherwise." },
                    "commonName":              { "type": "string", "description": "Most widely used common name for the identified rank" },
                    "descriptionPreschool":    { "type": "string", "description": "Durrell preschool-level description (simple, sensory, wonder-focused)" },
                    "descriptionElementary":   { "type": "string", "description": "Durrell elementary-level description (observable features, life cycle basics)" },
                    "descriptionSecondary":    { "type": "string", "description": "Durrell secondary-level description (ecology, adaptations, relationships)" },
                    "descriptionUniversity":   { "type": "string", "description": "Durrell university-level description (taxonomy, research context, conservation)" },
                    "guilds":                  { "type": "array", "items": { "type": "string", "enum": ["PARASITOID","PREDATOR","APEX_PREDATOR","POLLINATOR","DECOMPOSER","FOOD_WEB","MIGRATORY","KEYSTONE"] }, "description": "Functional ecological guilds" },
                    "beneficial":              { "type": "boolean", "description": "Whether this insect is beneficial in a garden/agricultural context" },
                    "features":                { "type": "array", "items": { "type": "string" }, "description": "Morphological field marks observed, ordered conspicuous to diagnostic: wing shape, coloration, antennae type, mouthparts, body segmentation, etc." },
                    "sightingNotes":           { "type": ["string", "null"], "description": "Notable observations about this sighting" },
                    "confidence":              { "type": "number", "minimum": 0, "maximum": 1, "description": "Confidence in identification (0.0-1.0)" },
                    "evidence":                { "type": "string", "description": "Which visible features support this identification" },
                    "alternatives":            { "type": ["string", "null"], "description": "JSON array of alternative candidates with name and confidence, or null if highly confident" },
                    "referenceUrl":            { "type": ["string", "null"], "description": "URL to the most relevant authoritative reference page for this taxon (e.g. https://eol.org/pages/7467 for Carabidae). Suggest the single best page from EOL, iNaturalist, or Wikipedia. Only include URLs with predictable structure — avoid sites with opaque numeric IDs." }
                  }
                }
                """;
        return new ToolSchema(TOOL_NAME,
                "Propose an insect identification based on the provided photograph.",
                schema);
    }

    /**
     * The location context vision is given: the naturalist's typed words, then, when the
     * observation has an area, a sentence naming the cell and asking for species out of range to
     * be ruled out. Null when there is neither.
     */
    static @Nullable String locationContext(@Nullable String typed, @Nullable GridCell area) {
        observer.arguments("locationContext", i -> i.valueObjectOrNull(area, "area")).throwWhenInvalid();
        boolean hasTyped = StringUtils.isNotBlank(typed);
        if (area == null) return hasTyped ? typed : null;
        String sentence = "Photographed within " + area.describe()
                + ". Treat this as the observation's location: rule out species whose known range does not include it.";
        return hasTyped ? typed + " " + sentence : sentence;
    }

    private String buildSystemPrompt(@Nullable String location) {
        String prompt = """
                You are an expert entomologist assisting a naturalist in identifying insects
                from photographs. For each identification:

                1. Examine the photograph carefully, noting morphological features (wing
                   venation, body shape, coloration, antennae, leg structure).
                2. Consider the geographic location if provided -- use it to narrow range maps
                   and eliminate look-alike species from other regions.
                3. Identify to the MOST SPECIFIC Linnaean rank your confidence supports:
                   - SPECIES: you can confidently name the species (e.g. Battus philenor)
                   - GENUS: you can identify the genus but not the species
                   - FAMILY: you can identify the family but not the genus
                   - ORDER: you can only identify the order
                   Set identifiedRank accordingly. Only provide genus/species fields when
                   your identifiedRank includes them. Do NOT guess a species if you are
                   not confident -- identify at family or order level instead.
                4. Provide four Durrell-level descriptions for the identified rank:
                   - Preschool: simple, sensory, wonder-focused (what a 4-year-old would notice)
                   - Elementary: observable features, life cycle basics (what a 10-year-old learns)
                   - Secondary: ecology, adaptations, relationships (high school biology level)
                   - University: taxonomy, research context, conservation status (expert level)
                5. List the morphological features you observed in the photo, ordered from
                   most conspicuous to most diagnostic. These should be specific, normalised
                   field marks (e.g. "halteres", "clubbed antennae", "elytra").
                6. Assess your confidence honestly. Below 0.7, name the specific features you
                   cannot confirm from the photo.
                7. List alternative candidates if confidence is below 0.9.
                8. Assign functional ecological guilds from the allowed list.
                9. If you know the URL to an authoritative reference page for this taxon
                   (e.g. Encyclopedia of Life, iNaturalist, Wikipedia, bugguide.net), include it as
                   referenceUrl. Only include URLs you are confident are correct — do
                   not guess numeric page IDs.

                Use the propose_insect_species tool to return your identification.
                """;
        if (StringUtils.isNotBlank(location)) {
            prompt += "\nLocation context: " + location;
        }
        return prompt;
    }

    private InsectIdentificationResult parseResult(ToolResult result) {
        try {
            JsonNode node = MAPPER.readTree(result.argumentsJson());
            String identifiedRank = node.get("identifiedRank").asText();
            Description description = new Description(
                    node.get("descriptionPreschool").asText(),
                    node.get("descriptionElementary").asText(),
                    node.get("descriptionSecondary").asText(),
                    node.get("descriptionUniversity").asText());
            String commonName = node.get("commonName").asText();
            String sightingNotes = node.hasNonNull("sightingNotes")
                    ? node.get("sightingNotes").asText() : null;

            TaxonomicOrder taxonomicOrder = TaxonomicOrder.of(node.get("order").asText());
            TaxonomicFamily taxonomicFamily = node.hasNonNull("family")
                    ? TaxonomicFamily.of(node.get("family").asText()) : null;
            TaxonomicGenus taxonomicGenus = node.hasNonNull("genus")
                    ? TaxonomicGenus.of(node.get("genus").asText()) : null;
            TaxonomicSpecies taxonomicSpecies = node.hasNonNull("species")
                    ? TaxonomicSpecies.of(node.get("species").asText()) : null;
            TaxonomicClassification taxonomy = new TaxonomicClassification(
                    taxonomicOrder, taxonomicFamily, taxonomicGenus, taxonomicSpecies);

            IdentifiedRankEntity identifiedEntity = buildIdentifiedEntity(
                    identifiedRank, description, commonName, sightingNotes, taxonomy);

            ArrayList<String> features = new ArrayList<String>();
            if (node.hasNonNull("features") && node.get("features").isArray()) {
                for (JsonNode f : node.get("features")) {
                    if (f.isTextual() && !f.asText().isBlank()) {
                        features.add(f.asText());
                    }
                }
            }

            // A missing or non-numeric confidence is handed on as null; catalogue refuses it before any side effect.
            Double confidence = node.hasNonNull("confidence") && node.get("confidence").isNumber()
                    ? node.get("confidence").asDouble() : null;
            String evidence = node.get("evidence").asText();
            Identification identification = new Identification(confidence, evidence, parseAlternatives(node));

            // handed on as written: catalogue counts a malformed address and leaves it out
            WebAddress referenceUrl = node.hasNonNull("referenceUrl") && !node.get("referenceUrl").asText().isBlank()
                    ? WebAddress.of(node.get("referenceUrl").asText()) : null;

            return new InsectIdentificationResult(identifiedEntity, taxonomy, identification,
                    List.copyOf(features), referenceUrl);
        } catch (Exception e) {
            observer.noticeError("parseResult", "jsonParse", e, Handling.WRAPPED);
            throw new IllegalStateException("Failed to parse vision identification result", e);
        }
    }

    /**
     * The catalog entity for the rank the model identified, named from the returned taxonomy rather than from a
     * slug the model writes, so its name rules ({@code nameIsGenusAndEpithet}, {@code nameIsSlugOf<Rank>}) always
     * hold. A taxonomy missing a part the rank's name needs is refused before the name is built.
     */
    private IdentifiedRankEntity buildIdentifiedEntity(
            String rank, Description description, String commonName,
            @Nullable String sightingNotes, TaxonomicClassification taxonomy) {
        // A model reply, not caller input: an unknown rank or a missing taxonomy part throws, and parseResult's
        // catch notices it as a WRAPPED jsonParse.
        MethodObserver methodObserver = observer.forMethod("buildIdentifiedEntity");
        methodObserver.state(s -> s
                .isTrue(rank != null && IDENTIFIABLE_RANKS.contains(rank), "identifiableRank"))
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
            case "ORDER" -> {
                methodObserver.state(s -> s
                        .namedValue(taxonomy.order(), "order"))
                        .throwWhenInvalid();
                yield new IdentifiedRankEntity.Order(new InsectOrderInfo(
                        slugs.orderName(), taxonomy.order(), description,
                        Set.of(CommonName.of(commonName)), null));
            }
            default -> throw new IllegalStateException("unreachable: " + rank);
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

    private List<Identification.Candidate> parseAlternatives(JsonNode node) {
        MethodObserver methodObserver = observer.forMethod("parseAlternatives");
        if (!node.hasNonNull("alternatives")) {
            return List.of();
        }
        JsonNode alt = node.get("alternatives");
        JsonNode array;
        try {
            array = alt.isTextual() ? MAPPER.readTree(alt.asText()) : alt;
        } catch (Exception e) {
            methodObserver.noticeError("jsonParse", e, Handling.SWALLOWED);
            return List.of();
        }
        if (methodObserver.state(s -> s.isTrue(array != null && array.isArray(), "alternativesArray"))
                .observe(Level.WARN)
                .isNotValid()) {
            return List.of();
        }
        ArrayList<Identification.Candidate> candidates = new ArrayList<Identification.Candidate>();
        for (JsonNode candidate : array) {
            String scientificName = candidate.hasNonNull("name") ? candidate.get("name").asText() : null;
            if (methodObserver.state(s -> s.notBlank(scientificName, "candidateNamed"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                continue;
            }
            String candidateCommonName = candidate.hasNonNull("commonName") ? candidate.get("commonName").asText() : null;
            // A runner-up's confidence is optional: a missing one is handed on as null. A non-numeric one is a
            // malformed reply, counted, and handed on as null too.
            methodObserver.state(s -> s.isTrue(!candidate.hasNonNull("confidence") || candidate.get("confidence").isNumber(),
                    "confidenceNumeric")).observe(Level.WARN);
            Double candidateConfidence = candidate.hasNonNull("confidence") && candidate.get("confidence").isNumber()
                    ? candidate.get("confidence").asDouble() : null;
            candidates.add(new Identification.Candidate(scientificName, candidateCommonName, candidateConfidence));
        }
        return List.copyOf(candidates);
    }

    /** Stage 0c onward, run while holding a {@code vision.identification} bulkhead permit. */
    private InsectRankName reserveStoreAndCatalogue(MethodObserver identifyObserver, ImageUpload upload,
                                                    ImageMetadata metadata,
                                                    NaturalistName naturalist, @Nullable String notes,
                                                    @Nullable GridCell area) {
        // 0c. STORE THE UPLOAD -- before the budget, so a refused photo or a full write bulkhead costs nothing
        FileName storedFileName = imageStore.store(SPACE, upload);
        MethodObserver methodObserver = observer.forMethod("reserveStoreAndCatalogue");

        // 0d. BUDGET RESERVATION -- refuses before any vision spend; the stored upload is deleted if a stage refuses or fails
        try {
            budget.reserve(naturalist);
        } catch (BudgetExceededException over) {
            // the upload goes first, so a refusal whose usage event fails to write still leaves no file behind
            IdentificationRefused overBudget = discardStored(methodObserver, storedFileName, new IdentificationRefused(
                    IdentificationRefused.Reason.BUDGET_EXHAUSTED, over.limitKind().name(), over.resetAt()));
            throw refusal(identifyObserver, naturalist, "withinBudget", overBudget);
        } catch (RuntimeException e) {
            methodObserver.noticeError("budgetReserve", e, Handling.RETHROWN);
            throw discardStored(methodObserver, storedFileName, e);
        }

        try {
            return catalogue(upload, metadata, naturalist, notes, area, storedFileName);
        } catch (RuntimeException e) {
            // one catch, whose job is to clean up after the store: what reaches it is a vision failure or a
            // catalog-transaction failure (the best-effort stages count their own), and the counter's
            // exception tag tells the two apart

            methodObserver.noticeError("catalogue", e, Handling.RETHROWN);
            throw discardStored(methodObserver, storedFileName, e);
        }
    }

    /**
     * Deletes the upload stored for an identification that was refused or failed after the store, and returns
     * {@code failure} for the caller to throw. A delete that fails is counted and carried on {@code failure}, since a
     * file left behind fills the disk.
     */
    private <E extends RuntimeException> E discardStored(MethodObserver methodObserver, FileName storedFileName, E failure) {
        try {
            imageStore.delete(SPACE, storedFileName);
        } catch (RuntimeException deleteFailure) {
            methodObserver.noticeError("fileDelete", deleteFailure, Handling.SWALLOWED);
            failure.addSuppressed(deleteFailure);
        }
        return failure;
    }
}
