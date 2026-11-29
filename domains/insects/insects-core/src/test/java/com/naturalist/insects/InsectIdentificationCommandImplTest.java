package com.naturalist.insects;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.WebAddress;
import com.naturalist.authority.AuthorityContent;
import com.naturalist.textgeneration.TextGenerationService;
import com.naturalist.featuresearch.FeatureSearch;
import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.AuthoritySource;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.ExternalAuthority;
import com.naturalist.authority.OnlineSource;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.EntityName;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.library.CitationAssociationCollection;
import com.naturalist.library.CitationAssociationQuery;
import com.naturalist.library.LibraryCommand;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.Identification;
import com.naturalist.observation.ImageRefusedException;
import com.naturalist.observation.StoredImage;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.data.FileName;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.ImageUpload;
import com.naturalist.observation.OrganismImage;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.observation.test.ImageFixtures;
import com.naturalist.resilience.Bulkhead;
import com.naturalist.resilience.CircuitBreaker;
import com.naturalist.resilience.RateLimitExceededException;
import com.naturalist.resilience.RateLimiter;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.Retry;
import com.naturalist.resilience.Timeout;
import com.naturalist.taxonomy.OrganismFeatureAssignment;
import com.naturalist.usage.BudgetExceededException;
import com.naturalist.usage.IdentificationBudget;
import com.naturalist.usage.LimitKind;
import com.naturalist.vision.Image;
import com.naturalist.vision.ImageMetadata;
import com.naturalist.vision.ToolResult;
import com.naturalist.vision.ToolSchema;
import com.naturalist.vision.VisionExchange;
import com.naturalist.vision.VisionService;
import io.micrometer.core.instrument.Counter;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import java.nio.file.Path;
import java.nio.file.Files;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.core.instrument.Metrics;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InsectIdentificationCommandImplTest {

    static final String SAMPLE_RESULT_JSON = """
            {
              "identifiedRank": "SPECIES",
              "order": "Diptera",
              "family": "Syrphidae",
              "genus": "Testus",
              "species": "fabricatus",
              "commonName": "Fabricated Hover Fly",
              "descriptionPreschool": "A tiny fly that hovers in the air like a helicopter.",
              "descriptionElementary": "The Fabricated Hover Fly is an imaginary species used for testing.",
              "descriptionSecondary": "Testus fabricatus is a fictitious Syrphid fly created for test purposes.",
              "descriptionUniversity": "T. fabricatus does not exist outside of unit tests.",
              "guilds": ["POLLINATOR"],
              "beneficial": true,
              "features": ["hovering flight", "yellow-black banding", "large compound eyes"],
              "sightingNotes": "Hovering near test fixture",
              "confidence": 0.85,
              "evidence": "Distinctive test coloration with unmistakable fabricated wing venation",
              "alternatives": null,
              "referenceUrl": "https://eol.org/pages/test-fabricatus"
            }
            """;

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectQuery query;
    @Wired
    InsectCatalogIdentificationTransaction catalogIdentificationTransaction;

    private final VisionService stubService = (image, tool, prompt) ->
            fixedExchange("propose_insect_species", SAMPLE_RESULT_JSON);

    /**
     * A single-turn {@link VisionExchange} whose {@link VisionExchange#result()} is fixed.
     * These tests never run a second turn, so {@link VisionExchange#respond} fails loudly.
     */
    private static VisionExchange fixedExchange(String toolName, String argumentsJson) {
        return new VisionExchange() {
            @Override
            public ToolResult result() {
                return new ToolResult(toolName, argumentsJson);
            }

            @Override
            public VisionExchange respond(String toolResultJson, ToolSchema nextTool) {
                throw new AssertionError("no second turn expected in this test");
            }
        };
    }

    /**
     * A stateful two-turn {@link VisionExchange}: {@link VisionExchange#result()} is the
     * scripted turn-1 identification; {@link VisionExchange#respond} (the reuse-resolution
     * turn) returns a fixed turn-2 exchange whose {@code resolve_features} result is
     * {@code turn2ResolveJson}. The returned exchange's own {@code respond} throws, so only
     * two turns are ever possible.
     */
    private static VisionExchange twoTurn(String turn1Json, String turn2ResolveJson) {
        return new VisionExchange() {
            @Override
            public ToolResult result() {
                return new ToolResult("propose_insect_species", turn1Json);
            }

            @Override
            public VisionExchange respond(String toolResultJson, ToolSchema nextTool) {
                return fixedExchange("resolve_features", turn2ResolveJson);
            }
        };
    }

    /**
     * Stub authority that confirms any entity name it is asked about.
     */
    private static final ExternalAuthority STUB_AUTHORITY = new ExternalAuthority() {
        private static final AuthoritySource SOURCE =
                new AuthoritySource("test", "Test Authority");

        @Override
        public AuthoritySource source() {
            return SOURCE;
        }

        @Override
        public Set<AuthorityReference> lookup(EntityName subject) {
            return Set.of(new AuthorityReference(SOURCE,
                    WebAddress.of("https://test.example.com/" + NamedValues.value(subject))));
        }

        @Override
        public AuthorityContent fetchContent(AuthorityReference ref) {
            return new AuthorityContent(ref, "Stub content for " + NamedValues.value(ref.url()));
        }
    };

    private InsectCommand.IdentificationCommand buildCommand(VisionService vision) {
        return buildCommand(com.naturalist.resilience.Resilience.noOp(), com.naturalist.usage.IdentificationBudget.noOp(), vision);
    }

    @Test
    void identify_returnsRankNameAndPersistsEntities() {
        InsectRankName rankName = buildCommand(stubService).identify(
                ImageUpload.of(JPEG), new ImageMetadata("Sacramento Valley, CA", null),
                NaturalistName.of("pat"), null, null);

        assertThat(rankName.value()).isEqualTo("testus-fabricatus");

        // Species persisted with parsed description
        InsectSpeciesName speciesName = InsectSpeciesName.of("testus-fabricatus");
        Optional<InsectSpeciesInfo> species = query.species().getByName(speciesName);
        assertThat(species).isPresent();
        assertThat(species.get().description().preschool()).contains("hovers in the air");

        // Parent ranks created
        assertThat(query.orders().getByName(InsectOrderName.of("diptera"))).isPresent();
        assertThat(query.families().getByName(InsectFamilyName.of("syrphidae"))).isPresent();
        assertThat(query.genera().getByName(InsectGenusName.of("testus"))).isPresent();

        // Image persisted
        InsectEntityCollections.ImageCollection images = query.images().forParentName(speciesName);
        assertThat(images.stream().toList()).hasSize(1);
        assertThat(store.read(InsectIdentificationCommandImpl.SPACE,
                images.stream().toList().getFirst().resourceName())).isPresent();
    }

    @Test
    void identify_namesTheSpeciesFromItsTaxonomy_ignoringAnySlugTheModelWrites() {
        String withAStraySlug = SAMPLE_RESULT_JSON.replace(
                "\"identifiedRank\": \"SPECIES\",", "\"name\": \"not-this-name\", \"identifiedRank\": \"SPECIES\",");
        VisionService vision = (image, tool, prompt) -> fixedExchange("propose_insect_species", withAStraySlug);

        InsectRankName rankName = buildCommand(vision).identify(
                ImageUpload.of(JPEG), new ImageMetadata("Sacramento Valley, CA", null),
                NaturalistName.of("pat"), null, null);

        assertThat(rankName.value()).isEqualTo("testus-fabricatus");
        assertThat(query.species().getByName(InsectSpeciesName.of("testus-fabricatus"))).isPresent();
        assertThat(query.species().getByName(InsectSpeciesName.of("not-this-name"))).isEmpty();
    }

    @Test
    void identify_namesAGenusFromItsTaxonomy() {
        String genusAnswer = SAMPLE_RESULT_JSON
                .replace("\"identifiedRank\": \"SPECIES\",", "\"identifiedRank\": \"GENUS\",")
                .replace("\"species\": \"fabricatus\",", "\"species\": null,");
        VisionService vision = (image, tool, prompt) -> fixedExchange("propose_insect_species", genusAnswer);

        InsectRankName rankName = buildCommand(vision).identify(
                ImageUpload.of(JPEG), new ImageMetadata("Sacramento Valley, CA", null),
                NaturalistName.of("pat"), null, null);

        assertThat(rankName).isEqualTo(InsectGenusName.of("testus"));
        assertThat(query.genera().getByName(InsectGenusName.of("testus"))).isPresent();
    }

    @Test
    void identify_aSpeciesAnswerMissingItsEpithet_isRefusedAndStoresNothing() throws IOException {
        String noEpithet = SAMPLE_RESULT_JSON.replace("\"species\": \"fabricatus\",", "\"species\": null,");
        VisionService vision = (image, tool, prompt) -> fixedExchange("propose_insect_species", noEpithet);
        InsectCommand.IdentificationCommand cmd = buildCommand(vision);

        assertThatThrownBy(() -> cmd.identify(
                ImageUpload.of(JPEG), new ImageMetadata("Sacramento Valley, CA", null), NaturalistName.of("pat"), null, null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Failed to parse vision identification result");

        assertThat(query.genera().getByName(InsectGenusName.of("testus"))).isEmpty();
        assertThat(filesUnder(imageRoot)).isEmpty();
    }

    /**
     * Before {@code InsectCatalogIdentificationTransaction} switched feature
     * persistence to {@code save()}, a re-identification of the same rank threw
     * {@code UniqueConstraintException} the instant vision reported a feature
     * string already in the catalog -- {@code InsectFeature.value} is
     * uniquely constrained and the command minted a fresh id and called
     * {@code insert()} unconditionally, every time, for every value. That threw
     * inside the (single) insect transaction, failing the whole identification,
     * not just the repeated feature. This test re-identifies the same species
     * from the same stub -- so vision reports the exact same three feature
     * strings both times -- and asserts: it does not throw, the feature catalog
     * does not grow (exact-string match reuses the existing rows; this is not
     * semantic dedup -- different phrasings of "the same" feature remain
     * separate rows), the assignment catalog does not grow either (the
     * (featureId, rankName) pair from the second call collides with the
     * first), and -- the sharp edge -- every persisted assignment's
     * {@code featureId} resolves to a real, persisted {@code InsectFeature}
     * row rather than the fresh id {@code resolveFeatures()} originally minted
     * and {@code save()} then discarded in favour of the existing one.
     */
    @Test
    void identify_reIdentifyingSameRankWithSameFeatures_doesNotGrowCatalogOrDangleFeatureIds() {
        // The FIRST identify mints the sample's three feature values, so the SECOND identify
        // finds them as exact-match candidates and (correctly) runs turn 2. This stub scripts
        // an EMPTY turn-2 resolution -- the model reuses nothing -- so every value falls
        // through to mint + save(), exactly the exact-string save()-reconciliation path this
        // test documents. (Turn 2 is never reached on the first, clean-corpus call.)
        InsectCommand.IdentificationCommand twoTurnCmd = buildCommand((img, tool, prompt) ->
                twoTurn(SAMPLE_RESULT_JSON, "{\"resolutions\":[]}"));
        ImageMetadata metadata = new ImageMetadata("Sacramento Valley, CA", null);

        twoTurnCmd.identify(ImageUpload.of(JPEG), metadata, NaturalistName.of("pat"), null, null);

        InsectFeatureTestEntitySource featureSource = nte.getNamed(InsectFeatureTestEntitySource.class);
        InsectFeatureAssignmentTestEntitySource assignmentSource = nte.getNamed(InsectFeatureAssignmentTestEntitySource.class);
        long featureCountAfterFirst = featureSource.entityStream().count();
        long assignmentCountAfterFirst = assignmentSource.entityStream().count();
        assertThat(featureCountAfterFirst).isGreaterThanOrEqualTo(3);

        // Same stub -> vision reports the exact same three feature strings again.
        twoTurnCmd.identify(ImageUpload.of(JPEG), metadata, NaturalistName.of("pat"), null, null);

        assertThat(featureSource.entityStream().count()).isEqualTo(featureCountAfterFirst);
        assertThat(assignmentSource.entityStream().count()).isEqualTo(assignmentCountAfterFirst);

        Set<InsectFeatureId> persistedFeatureIds = featureSource.entityStream()
                .map(InsectFeature::id)
                .collect(java.util.stream.Collectors.toSet());
        assertThat(assignmentSource.entityStream().map(OrganismFeatureAssignment::featureId))
                .as("every assignment's featureId must resolve to a persisted InsectFeature -- "
                        + "no dangling FK left over from save()'s id reconciliation")
                .allMatch(persistedFeatureIds::contains);
    }

    // ----- reuse-aware feature resolution (search + optional turn 2) -----

    /**
     * (a) No proposed feature resembles any existing feature, so no turn-2 candidates
     * exist and {@code respond} is never called (the single-turn {@link #stubService}
     * throws if it were). All three sample feature values are minted fresh — the
     * byte-for-byte pre-reuse behavior.
     */
    @Test
    void identify_noSimilarCandidates_mintsAllFeaturesNew_singleTurn() {
        InsectFeatureTestEntitySource featureSource = nte.getNamed(InsectFeatureTestEntitySource.class);
        long before = featureSource.entityStream().count();

        buildCommand(stubService).identify(ImageUpload.of(JPEG), new ImageMetadata("Sacramento Valley, CA", null),
                NaturalistName.of("pat"), null, null);

        assertThat(featureSource.entityStream().count()).isEqualTo(before + 3);
        assertThat(featureSource.entityStream().map(InsectFeature::value).toList())
                .contains("hovering flight", "yellow-black banding", "large compound eyes");
    }

    /**
     * (b) The model resolves a proposed value to an existing (near-variant) feature: the
     * assignment for that value links to the EXISTING feature id and NO new feature row is
     * minted for it. The seeded {@code "hovering flight pattern"} is a Jaccard near-variant
     * of the sample's {@code "hovering flight"}, so the search surfaces it and turn 2 runs;
     * the scripted resolution reuses it. The other two sample values (no candidates) still
     * mint, so the catalog grows by exactly two, not three.
     */
    @Test
    void identify_resolvedToExisting_reusesIdWithoutMintingNewRow() {
        InsectFeatureTestEntitySource featureSource = nte.getNamed(InsectFeatureTestEntitySource.class);
        InsectFeatureId existingId = InsectFeatureId.create();
        featureSource.insert(InsectFeature.of(existingId, "hovering flight pattern"));
        long before = featureSource.entityStream().count();

        String turn2 = """
                {"resolutions":[
                  {"proposed":"hovering flight","decision":"reuse","existingValue":"hovering flight pattern"}
                ]}
                """;
        VisionExchange exchange = twoTurn(SAMPLE_RESULT_JSON, turn2);
        InsectCommand.IdentificationCommand cmd = buildCommand((image, tool, prompt) -> exchange);

        cmd.identify(ImageUpload.of(JPEG), new ImageMetadata("Sacramento Valley, CA", null),
                NaturalistName.of("pat"), null, null);

        // Only the two non-reused sample values were minted; "hovering flight" reused the seed.
        assertThat(featureSource.entityStream().count()).isEqualTo(before + 2);
        assertThat(featureSource.entityStream().map(InsectFeature::value).toList())
                .doesNotContain("hovering flight")
                .contains("hovering flight pattern");

        // The persisted assignment for the reused value points at the EXISTING seeded id.
        InsectFeatureAssignmentTestEntitySource assignmentSource = nte.getNamed(InsectFeatureAssignmentTestEntitySource.class);
        InsectSpeciesName speciesRank = InsectSpeciesName.of("testus-fabricatus");
        assertThat(assignmentSource.entityStream()
                .filter(a -> a.rankName().equals(speciesRank))
                .map(OrganismFeatureAssignment::featureId)
                .toList())
                .contains(existingId);
    }

    /**
     * (c) Candidates exist (turn 2 runs) but the model marks the proposed value {@code new};
     * it is minted fresh and the seeded near-variant is left untouched.
     */
    @Test
    void identify_resolvedNew_mintsFreshFeature() {
        InsectFeatureTestEntitySource featureSource = nte.getNamed(InsectFeatureTestEntitySource.class);
        featureSource.insert(InsectFeature.of(InsectFeatureId.create(), "hovering flight pattern"));
        long before = featureSource.entityStream().count();

        String turn2 = """
                {"resolutions":[
                  {"proposed":"hovering flight","decision":"new","existingValue":null}
                ]}
                """;
        VisionExchange exchange = twoTurn(SAMPLE_RESULT_JSON, turn2);
        InsectCommand.IdentificationCommand cmd = buildCommand((image, tool, prompt) -> exchange);

        cmd.identify(ImageUpload.of(JPEG), new ImageMetadata("Sacramento Valley, CA", null),
                NaturalistName.of("pat"), null, null);

        // All three sample values minted fresh; the seeded near-variant untouched.
        assertThat(featureSource.entityStream().count()).isEqualTo(before + 3);
        assertThat(featureSource.entityStream().map(InsectFeature::value).toList())
                .contains("hovering flight", "hovering flight pattern");
    }

    @Test
    void identify_persistsCitationAssociationWhenCitationAlreadyExists() {
        InsectCommand.IdentificationCommand cmd = buildCommand(stubService);

        // Pre-seed the deterministic citation slug the command derives for the
        // identified species rank ("test-testus-fabricatus" = source id "test" +
        // rank slug) with no matching association yet -- this is the state a
        // second identification of an already-cited rank produces: the citation
        // already exists, but this call must still attribute (create the
        // association for) the rank it identifies.
        CitationName citationName = CitationName.of("test-testus-fabricatus");
        OnlineSource preExisting = new OnlineSource(
                citationName,
                new AuthorityReference(new AuthoritySource("test", "Test Authority"),
                        WebAddress.of("https://test.example.com/testus-fabricatus")),
                "Pre-existing citation", null, null, null);
        nte.get(LibraryCommand.class).citations().insert(preExisting);

        cmd.identify(ImageUpload.of(JPEG), new ImageMetadata("Sacramento Valley, CA", null),
                NaturalistName.of("pat"), null, null);

        CitationAssociationCollection associations = nte.get(CitationAssociationQuery.class).findByCitationName(citationName);
        assertThat(associations.size()).isEqualTo(1);
    }

    @Test
    void identify_parsesAlternativesJsonArrayIntoTypedCandidates() {
        String jsonWithAlternatives = SAMPLE_RESULT_JSON.replace(
                "\"alternatives\": null",
                "\"alternatives\": \"[{\\\"name\\\": \\\"Oncopeltus fasciatus\\\", "
                        + "\\\"commonName\\\": \\\"Large Milkweed Bug\\\", \\\"confidence\\\": 0.12}]\"");
        VisionService withAlternatives = (image, tool, prompt) ->
                fixedExchange("propose_insect_species", jsonWithAlternatives);
        InsectCommand.IdentificationCommand cmd = buildCommand(withAlternatives);
        InsectRankName rankName = cmd.identify(
                ImageUpload.of(JPEG), new ImageMetadata(null, null),
                NaturalistName.of("pat"), null, null);

        Page<OrganismObservation<InsectObservationId, InsectRankName>> obs = query.observations().findPage(PageRequest.console(0));
        Optional<OrganismObservation<InsectObservationId, InsectRankName>> withId = obs.content().stream()
                .filter(o -> o.subject().equals(rankName)
                        && o.identification() != null)
                .findFirst();
        assertThat(withId).isPresent();
        assertThat(withId.get().identification().alternatives()).hasSize(1);
        assertThat(withId.get().identification().alternatives().getFirst().scientificName())
                .isEqualTo("Oncopeltus fasciatus");
    }

    @Test
    void identify_keepsARunnerUpWithNoConfidence() {
        String jsonWithAlternatives = SAMPLE_RESULT_JSON.replace(
                "\"alternatives\": null",
                "\"alternatives\": \"[{\\\"name\\\": \\\"Oncopeltus fasciatus\\\"}]\"");
        VisionService withAlternatives = (image, tool, prompt) ->
                fixedExchange("propose_insect_species", jsonWithAlternatives);
        InsectCommand.IdentificationCommand cmd = buildCommand(withAlternatives);
        InsectRankName rankName = cmd.identify(
                ImageUpload.of(JPEG), new ImageMetadata(null, null),
                NaturalistName.of("pat"), null, null);

        Page<OrganismObservation<InsectObservationId, InsectRankName>> obs = query.observations().findPage(PageRequest.console(0));
        Optional<OrganismObservation<InsectObservationId, InsectRankName>> withId = obs.content().stream()
                .filter(o -> o.subject().equals(rankName)
                        && o.identification() != null)
                .findFirst();
        assertThat(withId).isPresent();
        assertThat(withId.get().identification().alternatives()).hasSize(1);
        Identification.Candidate runnerUp = withId.get().identification().alternatives().getFirst();
        assertThat(runnerUp.scientificName()).isEqualTo("Oncopeltus fasciatus");
        assertThat(runnerUp.confidence()).isNull();
    }

    @Test
    void identify_countsANonNumericRunnerUpConfidenceAndKeepsTheRunnerUp() {
        String jsonWithAlternatives = SAMPLE_RESULT_JSON.replace(
                "\"alternatives\": null",
                "\"alternatives\": \"[{\\\"name\\\": \\\"Oncopeltus fasciatus\\\", \\\"confidence\\\": \\\"high\\\"}]\"");
        VisionService withAlternatives = (image, tool, prompt) ->
                fixedExchange("propose_insect_species", jsonWithAlternatives);
        InsectCommand.IdentificationCommand cmd = buildCommand(withAlternatives);
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            InsectRankName rankName = cmd.identify(
                    ImageUpload.of(JPEG), new ImageMetadata(null, null),
                    NaturalistName.of("pat"), null, null);

            Counter counter = meters.find("naturalist.invariant.check").tag("outcome", "violated")
                    .tag("name", "InsectIdentificationCommandImpl.parseAlternatives.confidenceNumeric").counter();
            assertThat(counter).isNotNull();
            assertThat(counter.count()).isEqualTo(1.0);

            Page<OrganismObservation<InsectObservationId, InsectRankName>> obs = query.observations().findPage(PageRequest.console(0));
            Optional<OrganismObservation<InsectObservationId, InsectRankName>> withId = obs.content().stream()
                    .filter(o -> o.subject().equals(rankName)
                            && o.identification() != null)
                    .findFirst();
            assertThat(withId).isPresent();
            assertThat(withId.get().identification().alternatives()).hasSize(1);
            assertThat(withId.get().identification().alternatives().getFirst().confidence()).isNull();
        } finally {
            Metrics.removeRegistry(meters);
        }
    }

    @Test
    void identify_includesLocationInPrompt() {
        String[] promptCapture = new String[1];
        VisionService capturing = (image, tool, prompt) -> {
            promptCapture[0] = prompt;
            return fixedExchange("propose_insect_species", SAMPLE_RESULT_JSON);
        };
        InsectCommand.IdentificationCommand cmd = buildCommand(capturing);
        cmd.identify(ImageUpload.of(JPEG), new ImageMetadata("Deer Creek, Butte County, CA", null),
                NaturalistName.of("pat"), null, null);

        assertThat(promptCapture[0]).contains("Deer Creek, Butte County, CA");
    }

    @Test
    void identify_omitsLocationWhenNull() {
        String[] promptCapture = new String[1];
        VisionService capturing = (image, tool, prompt) -> {
            promptCapture[0] = prompt;
            return fixedExchange("propose_insect_species", SAMPLE_RESULT_JSON);
        };
        InsectCommand.IdentificationCommand cmd = buildCommand(capturing);
        cmd.identify(ImageUpload.of(JPEG), new ImageMetadata(null, null),
                NaturalistName.of("pat"), null, null);

        assertThat(promptCapture[0]).doesNotContain("Location context:");
    }

    @Test
    void identify_reserves_budget_before_calling_vision() {
        AtomicBoolean visionCalled = new java.util.concurrent.atomic.AtomicBoolean(false);
        VisionService trackingVision = (image, tool, prompt) -> {
            visionCalled.set(true);
            return fixedExchange("propose_insect_species", SAMPLE_RESULT_JSON);
        };
        com.naturalist.usage.IdentificationBudget exceededBudget = naturalist -> {
            throw new com.naturalist.usage.BudgetExceededException(
                    com.naturalist.usage.LimitKind.MONTHLY,
                    java.time.Instant.parse("2026-09-01T00:00:00Z"));
        };
        InsectCommand.IdentificationCommand cmd = buildCommand(com.naturalist.resilience.Resilience.noOp(), exceededBudget, trackingVision);

        assertThatThrownBy(() -> cmd.identify(
                ImageUpload.of(JPEG), new ImageMetadata("Sacramento Valley, CA", null), NaturalistName.of("pat"), null, null))
                .isInstanceOfSatisfying(IdentificationRefused.class, refused ->
                        assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.BUDGET_EXHAUSTED));

        assertThat(visionCalled.get()).isFalse();
    }

    /**
     * Proves the rate gate runs BEFORE budget reservation: a {@link RateLimiter}
     * that throws on its second permit (the second {@code identify} call within
     * this test) makes {@code identify} throw {@link IdentificationRefused} with reason
     * {@code RATE_LIMITED} and neither reserves budget (no
     * {@code UsageEvent} is inserted -- verified indirectly via the tracking
     * {@code IdentificationBudget} never being called) nor calls vision. Mirrors
     * {@link #identify_reserves_budget_before_calling_vision}'s structure, one
     * gate earlier in the pipeline.
     */
    @Test
    void identify_rateGateRuns_beforeBudgetReservation_andBeforeVision() {
        AtomicBoolean visionCalled = new java.util.concurrent.atomic.AtomicBoolean(false);
        VisionService trackingVision = (image, tool, prompt) -> {
            visionCalled.set(true);
            return fixedExchange("propose_insect_species", SAMPLE_RESULT_JSON);
        };
        AtomicInteger budgetReserveCalls = new java.util.concurrent.atomic.AtomicInteger(0);
        com.naturalist.usage.IdentificationBudget trackingBudget = naturalist ->
                budgetReserveCalls.incrementAndGet();

        AtomicInteger permitCalls = new java.util.concurrent.atomic.AtomicInteger(0);
        RateLimiter rejectOnSecondCall = new RateLimiter() {
            @Override
            public <T> T execute(java.util.function.Supplier<T> supplier) {
                if (permitCalls.incrementAndGet() >= 2) {
                    throw new RateLimitExceededException(
                            "Rate limit exceeded for strategy 'vision.identification'",
                            "vision.identification");
                }
                return supplier.get();
            }

            @Override
            public void execute(Runnable runnable) {
                execute(() -> {
                    runnable.run();
                    return null;
                });
            }

            @Override
            public RateLimiter forKey(String key) {
                return this;
            }
        };

        AtomicInteger bulkheadEntries = new java.util.concurrent.atomic.AtomicInteger(0);
        Bulkhead trackingBulkhead = new Bulkhead() {
            @Override
            public <T> T execute(java.util.function.Supplier<T> supplier) {
                bulkheadEntries.incrementAndGet();
                return supplier.get();
            }

            @Override
            public void execute(Runnable runnable) {
                execute(() -> {
                    runnable.run();
                    return null;
                });
            }
        };

        InsectCommand.IdentificationCommand cmd = buildCommand(
                new RejectingBulkheadResilience(rejectOnSecondCall, trackingBulkhead), trackingBudget, trackingVision);

        ImageMetadata metadata = new ImageMetadata("Sacramento Valley, CA", null);

        // First call: the rate limiter permits it through -- budget reserves and vision runs.
        cmd.identify(ImageUpload.of(JPEG), metadata, NaturalistName.of("pat"), null, null);
        assertThat(budgetReserveCalls.get()).isEqualTo(1);
        assertThat(visionCalled.get()).isTrue();

        // Second call: the rate limiter rejects -- budget is never reserved and vision
        // is never called again.
        visionCalled.set(false);
        assertThatThrownBy(() -> cmd.identify(
                ImageUpload.of(JPEG), metadata, NaturalistName.of("pat"), null, null))
                .isInstanceOfSatisfying(IdentificationRefused.class, refused ->
                        assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.RATE_LIMITED));

        assertThat(budgetReserveCalls.get())
                .as("budget.reserve() must not run once the rate limiter rejects")
                .isEqualTo(1);
        assertThat(visionCalled.get())
                .as("vision must not be called once the rate limiter rejects")
                .isFalse();
        assertThat(bulkheadEntries.get())
                .as("the bulkhead must not be entered once the rate limiter rejects")
                .isEqualTo(1);
    }

    /**
     * The graph's identification command, after handing this test's resilience, budget, vision service, stub
     * authority and image store to the insects context. The graph builds the command once, so a test calls this
     * once.
     */
    private InsectCommand.IdentificationCommand buildCommand(Resilience resilience, IdentificationBudget budget, VisionService vision) {
        InsectsTestContextInternal context = nte.context(InsectsTestContextInternal.class);
        context.fake(Resilience.class, resilience);
        context.fake(IdentificationBudget.class, budget);
        context.fake(VisionService.class, vision);
        context.fake(ExternalAuthority.class, STUB_AUTHORITY);
        context.fake(ImageStore.class, store);
        return nte.get(InsectCommand.IdentificationCommand.class);
    }

    /**
     * A second, third or fourth command in one test, each over its own resilience and budget. The test's graph
     * holds one command, so these are wired by hand; every other argument is the one the graph gives the
     * graph-built command.
     */
    @SuppressWarnings("unchecked")
    private InsectIdentificationCommandImpl handBuiltCommand(Resilience resilience, IdentificationBudget budget, VisionService vision) {
        return new InsectIdentificationCommandImpl(
                resilience,
                budget,
                vision,
                nte.get(TextGenerationService.class),
                nte.get(ExternalAuthority.class),
                nte.get(LibraryCommand.class),
                query,
                (FeatureSearch<InsectFeatureId>) nte.get(FeatureSearch.class),
                nte.get(ImageStore.class),
                catalogIdentificationTransaction);
    }

    private static List<Path> filesUnder(Path root) throws IOException {
        try (Stream<Path> walk = Files.walk(root)) {
            return walk.filter(Files::isRegularFile).toList();
        }
    }

    /**
     * A {@link com.naturalist.resilience.Resilience} that mirrors
     * {@link com.naturalist.resilience.Resilience#noOp()} for every primitive except
     * {@code rateLimiter}: by default its {@code execute} always throws
     * {@link RateLimitExceededException} (copied from {@code InsectsControllerRateLimitedTest});
     * the one-argument form hands out the given limiter instead.
     */
    private static final class RejectingRateLimiterResilience implements Resilience {
        private final RateLimiter limiter;

        RejectingRateLimiterResilience() {
            this(new RateLimiter() {
                @Override
                public <T> T execute(java.util.function.Supplier<T> supplier) {
                    throw new RateLimitExceededException(
                            "Rate limit exceeded for strategy 'vision.identification'",
                            "vision.identification");
                }

                @Override
                public void execute(Runnable runnable) {
                    execute(() -> {
                        runnable.run();
                        return null;
                    });
                }

                @Override
                public RateLimiter forKey(String key) {
                    return this;
                }
            });
        }

        RejectingRateLimiterResilience(RateLimiter limiter) {
            this.limiter = limiter;
        }

        @Override
        public Retry retry(String name) {
            return Resilience.noOp().retry(name);
        }

        @Override
        public Timeout timeout(String name) {
            return Resilience.noOp().timeout(name);
        }

        @Override
        public CircuitBreaker circuitBreaker(String name) {
            return Resilience.noOp().circuitBreaker(name);
        }

        @Override
        public Bulkhead bulkhead(String name) {
            return Resilience.noOp().bulkhead(name);
        }

        @Override
        public RateLimiter rateLimiter(String name) {
            return limiter;
        }

        @Override
        public Set<String> retryNames() {
            return Set.of();
        }

        @Override
        public Set<String> timeoutNames() {
            return Set.of();
        }

        @Override
        public Set<String> circuitBreakerNames() {
            return Set.of();
        }

        @Override
        public Set<String> bulkheadNames() {
            return Set.of();
        }

        @Override
        public Set<String> rateLimiterNames() {
            return Set.of("vision.identification");
        }
    }

    /** A minimal upload the image store can decode. */
    private static final byte[] JPEG = ImageFixtures.decodableJpeg();

    /** Per-test image-store root, created and removed by JUnit. */
    @org.junit.jupiter.api.io.TempDir
    Path imageRoot;

    private ImageStore store;

    @org.junit.jupiter.api.BeforeEach
    void createStore() {
        store = new com.naturalist.observation.filesystem.FilesystemImageStore(imageRoot, com.naturalist.resilience.Resilience.noOp());
    }

    @Test
    void identify_pipelineFailure_deletesStoredFile() throws IOException {
        VisionService failing = (image, tool, prompt) -> {
            throw new IllegalStateException("vision exploded");
        };
        InsectCommand.IdentificationCommand cmd = buildCommand(failing);

        assertThatThrownBy(() -> cmd.identify(
                ImageUpload.of(JPEG), new ImageMetadata("Sacramento Valley, CA", null), NaturalistName.of("pat"), null, null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("vision exploded");

        assertThat(filesUnder(imageRoot)).isEmpty();
    }

    @Test
    void identify_pipelineFailure_whenDeleteAlsoFails_countsTheFailedCleanup() {
        ImageStore real = store;
        store = new ImageStore() {
            @Override
            public FileName store(String space, ImageUpload upload) {
                return real.store(space, upload);
            }

            @Override
            public Optional<StoredImage> read(
                    String space, FileName name, com.naturalist.observation.ImageVariant variant) {
                return real.read(space, name, variant);
            }

            @Override
            public void requireStorable(ImageUpload upload) {
                real.requireStorable(upload);
            }

            @Override
            public void delete(String space, FileName name) {
                throw new UncheckedIOException(new IOException("disk said no"));
            }
        };
        VisionService failing = (image, tool, prompt) -> {
            throw new IllegalStateException("vision exploded");
        };
        InsectCommand.IdentificationCommand cmd = buildCommand(failing);
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            assertThatThrownBy(() -> cmd.identify(
                    ImageUpload.of(JPEG), new ImageMetadata("Sacramento Valley, CA", null), NaturalistName.of("pat"), null, null))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("vision exploded")
                    .satisfies(e -> assertThat(e.getSuppressed()).hasSize(1));

            Counter counter = meters.find("naturalist.invariant.check")
                    .tag("name", "InsectIdentificationCommandImpl.reserveStoreAndCatalogue.fileDelete")
                    .tag("handling", "swallowed")
                    .counter();
            assertThat(counter).isNotNull();
            assertThat(counter.count()).isEqualTo(1.0);
        } finally {
            Metrics.removeRegistry(meters);
        }
    }

    @Test
    void identify_rateLimited_storesNothing() throws IOException {
        InsectCommand.IdentificationCommand cmd = buildCommand(new RejectingRateLimiterResilience(),
                IdentificationBudget.noOp(), stubService);

        assertThatThrownBy(() -> cmd.identify(
                ImageUpload.of(JPEG), new ImageMetadata("Sacramento Valley, CA", null), NaturalistName.of("pat"), null, null))
                .isInstanceOfSatisfying(IdentificationRefused.class, refused ->
                        assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.RATE_LIMITED));

        assertThat(filesUnder(imageRoot)).isEmpty();
    }

    @Test
    void identify_overBudget_storesNothing() throws IOException {
        Instant resetAt = Instant.parse("2026-09-01T00:00:00Z");
        IdentificationBudget exceeded = naturalist -> {
            throw new BudgetExceededException(
                    LimitKind.MONTHLY, resetAt);
        };
        InsectCommand.IdentificationCommand cmd = buildCommand(Resilience.noOp(), exceeded, stubService);

        assertThatThrownBy(() -> cmd.identify(
                ImageUpload.of(JPEG), new ImageMetadata("Sacramento Valley, CA", null), NaturalistName.of("pat"), null, null))
                .isInstanceOfSatisfying(IdentificationRefused.class, refused -> {
                    assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.BUDGET_EXHAUSTED);
                    assertThat(refused.detail()).isEqualTo("MONTHLY");
                    assertThat(refused.resetAt()).isEqualTo(resetAt);
                });

        assertThat(filesUnder(imageRoot)).isEmpty();
    }

    @Test
    void identify_notesOverMaxLength_isRefusedBeforeVisionAndStoresNothing() throws IOException {
        AtomicBoolean visionCalled = new java.util.concurrent.atomic.AtomicBoolean(false);
        VisionService trackingVision = (image, tool, prompt) -> {
            visionCalled.set(true);
            return fixedExchange("propose_insect_species", SAMPLE_RESULT_JSON);
        };
        InsectCommand.IdentificationCommand cmd = buildCommand(trackingVision);
        String tooLong = "a".repeat(com.naturalist.observation.OrganismObservation.MAX_NOTES_LENGTH + 1);

        assertThatThrownBy(() -> cmd.identify(
                ImageUpload.of(JPEG), new ImageMetadata("Sacramento Valley, CA", null), NaturalistName.of("pat"), tooLong, null))
                .isInstanceOf(com.naturalist.exception.InvariantViolationException.class)
                .hasMessageContaining("notes");

        assertThat(visionCalled.get()).isFalse();
        assertThat(filesUnder(imageRoot)).isEmpty();
    }

    @Test
    void identify_success_storesTheUpload() {
        InsectRankName rankName = buildCommand(stubService).identify(
                ImageUpload.of(JPEG), new ImageMetadata("Sacramento Valley, CA", null), NaturalistName.of("pat"), null, null);

        List<OrganismImage<InsectImageId, InsectObservationId, InsectRankName>> images = query.images().forParentName(rankName).stream().toList();
        assertThat(images).hasSize(1);
        Optional<StoredImage> stored = store.read(InsectIdentificationCommandImpl.SPACE, images.getFirst().resourceName());
        assertThat(stored).isPresent();
        assertThat(stored.get().readAllBytes()).isEqualTo(JPEG);
    }

    /**
     * A {@link com.naturalist.resilience.Resilience} that mirrors
     * {@link com.naturalist.resilience.Resilience#noOp()} except for {@code bulkhead}: by default
     * its {@code execute} always throws {@link com.naturalist.resilience.BulkheadFullException};
     * the two-argument form hands out the given rate limiter and bulkhead instead, so a test can
     * observe the order of the gates.
     */
    private static final class RejectingBulkheadResilience implements Resilience {
        private final RateLimiter limiter;

        private final Bulkhead bulkhead;

        RejectingBulkheadResilience() {
            this(Resilience.noOp().rateLimiter("vision.identification"), new Bulkhead() {
                @Override
                public <T> T execute(java.util.function.Supplier<T> supplier) {
                    throw new com.naturalist.resilience.BulkheadFullException(
                            "Bulkhead full for strategy 'vision.identification'", "vision.identification");
                }

                @Override
                public void execute(Runnable runnable) {
                    execute(() -> {
                        runnable.run();
                        return null;
                    });
                }
            });
        }

        RejectingBulkheadResilience(RateLimiter limiter, Bulkhead bulkhead) {
            this.limiter = limiter;
            this.bulkhead = bulkhead;
        }

        @Override
        public Retry retry(String name) {
            return Resilience.noOp().retry(name);
        }

        @Override
        public Timeout timeout(String name) {
            return Resilience.noOp().timeout(name);
        }

        @Override
        public CircuitBreaker circuitBreaker(String name) {
            return Resilience.noOp().circuitBreaker(name);
        }

        @Override
        public Bulkhead bulkhead(String name) {
            return bulkhead;
        }

        @Override
        public RateLimiter rateLimiter(String name) {
            return limiter;
        }

        @Override
        public Set<String> retryNames() {
            return Set.of();
        }

        @Override
        public Set<String> timeoutNames() {
            return Set.of();
        }

        @Override
        public Set<String> circuitBreakerNames() {
            return Set.of();
        }

        @Override
        public Set<String> bulkheadNames() {
            return Set.of("vision.identification");
        }

        @Override
        public Set<String> rateLimiterNames() {
            return Set.of("vision.identification");
        }
    }

    /**
     * A full bulkhead refuses the identification as {@code BUSY} before the budget is reserved,
     * before the upload is stored and before vision runs, so a turned-away caller costs nothing.
     */
    @Test
    void identify_bulkheadRejection_refusesBusy_beforeBudgetStoreAndVision() throws IOException {
        AtomicBoolean visionCalled = new AtomicBoolean(false);
        VisionService trackingVision = (image, tool, prompt) -> {
            visionCalled.set(true);
            return fixedExchange("propose_insect_species", SAMPLE_RESULT_JSON);
        };
        AtomicInteger budgetReserveCalls = new AtomicInteger(0);
        IdentificationBudget trackingBudget = naturalist -> budgetReserveCalls.incrementAndGet();
        InsectCommand.IdentificationCommand cmd = buildCommand(new RejectingBulkheadResilience(), trackingBudget, trackingVision);

        assertThatThrownBy(() -> cmd.identify(
                ImageUpload.of(JPEG), new ImageMetadata("Sacramento Valley, CA", null), NaturalistName.of("pat"), null, null))
                .isInstanceOfSatisfying(IdentificationRefused.class, refused ->
                        assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.BUSY));

        assertThat(budgetReserveCalls.get()).as("budget.reserve() must not run once the bulkhead rejects").isZero();
        assertThat(visionCalled.get()).isFalse();
        assertThat(filesUnder(imageRoot)).as("nothing is stored for a refused identification").isEmpty();
    }

    /**
     * Every refusal -- rate, bulkhead, budget -- tells the budget seam who was refused (the usage
     * domain keeps one {@code identification-refused} row for client relations) and is observed as
     * a WARN violation, so a spike in refusals is visible to monitoring. A permitted identification
     * records no refusal.
     */
    @Test
    void identify_eachRefusal_recordsTheNaturalist_andObservesAWarnViolation() {
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            NaturalistName pat = NaturalistName.of("pat");
            ArrayList<NaturalistName> refused = new ArrayList<NaturalistName>();
            IdentificationBudget recording = new IdentificationBudget() {
                @Override
                public void reserve(NaturalistName naturalist) {
                }

                @Override
                public void refused(NaturalistName naturalist) {
                    refused.add(naturalist);
                }
            };
            IdentificationBudget overBudget = new IdentificationBudget() {
                @Override
                public void reserve(NaturalistName naturalist) {
                    throw new BudgetExceededException(LimitKind.DAILY, Instant.parse("2026-11-04T00:00:00Z"));
                }

                @Override
                public void refused(NaturalistName naturalist) {
                    refused.add(naturalist);
                }
            };

            buildCommand(Resilience.noOp(), recording, stubService)
                    .identify(ImageUpload.of(JPEG), new ImageMetadata("Sacramento Valley, CA", null), pat, null, null);
            assertThat(refused).as("a permitted identification records no refusal").isEmpty();

            for (InsectIdentificationCommandImpl cmd : List.of(
                    handBuiltCommand(new RejectingRateLimiterResilience(), recording, stubService),
                    handBuiltCommand(new RejectingBulkheadResilience(), recording, stubService),
                    handBuiltCommand(Resilience.noOp(), overBudget, stubService))) {
                assertThatThrownBy(() -> cmd.identify(
                        ImageUpload.of(JPEG), new ImageMetadata("Sacramento Valley, CA", null), pat, null, null))
                        .isInstanceOf(IdentificationRefused.class);
            }

            assertThat(refused).containsExactly(pat, pat, pat);
            for (String check : List.of("withinRate", "notBusy", "withinBudget")) {
                Counter counter = meters.find("naturalist.invariant.check").tag("outcome", "violated")
                        .tag("name", "InsectIdentificationCommandImpl.identify." + check).counter();
                assertThat(counter).as(check).isNotNull();
                assertThat(counter.count()).as(check).isEqualTo(1.0);
            }
        } finally {
            Metrics.removeRegistry(meters);
        }
    }

    // ----- the area: resolved, persisted, and handed to vision as range context -----

    /** The cell Portland, Oregon (45.52, -122.68) snaps to. */
    private static final GridCell PORTLAND_CELL = GridCell.of(1092, -2945);

    private static final String PORTLAND_SENTENCE = "Photographed within 45.50–45.54°N, 122.71–122.67°W. "
            + "Treat this as the observation's location: rule out species whose known range does not include it.";

    /** The image the vision service was handed, captured by {@link #capturingVision}. */
    private final AtomicReference<Image> seenByVision = new AtomicReference<>();

    private final VisionService capturingVision = (image, tool, prompt) -> {
        seenByVision.set(image);
        return fixedExchange("propose_insect_species", SAMPLE_RESULT_JSON);
    };

    /** A JPEG that walks as segments and carries an Exif fix at Portland and an orientation. */
    private static ImageUpload portlandUpload() {
        return ImageUpload.of(ImageFixtures.decodableJpeg(
                ImageFixtures.app1Exif(ByteOrder.BIG_ENDIAN, 6, 45.52, -122.68)));
    }

    /** The one observation the identification of {@code rankName} recorded. */
    private OrganismObservation<InsectObservationId, InsectRankName> observationOf(InsectRankName rankName) {
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image = query.images().forParentName(rankName).stream().toList().getFirst();
        return query.observations().getByName(image.observationId()).orElseThrow();
    }

    @Test
    void identify_sendsTheAreaSentence_andStrippedBytes_toVision() {
        buildCommand(capturingVision).identify(portlandUpload(), new ImageMetadata("Sacramento Valley, CA", null),
                NaturalistName.of("pat"), null, PORTLAND_CELL);

        assertThat(seenByVision.get().metadata().location()).isEqualTo("Sacramento Valley, CA " + PORTLAND_SENTENCE);
        assertThat(ImageUpload.of(seenByVision.get().bytes()).gps()).isEmpty();
    }

    @Test
    void identify_persistsTheArea_andKeepsTypedLocationSeparate() {
        InsectRankName rankName = buildCommand(capturingVision).identify(portlandUpload(),
                new ImageMetadata("Sacramento Valley, CA", null), NaturalistName.of("pat"), null, PORTLAND_CELL);

        OrganismObservation<InsectObservationId, InsectRankName> observation = observationOf(rankName);
        assertThat(observation.area()).isEqualTo(PORTLAND_CELL);
        assertThat(observation.location()).isEqualTo("Sacramento Valley, CA");
    }

    @Test
    void identify_claimedAreaWinsOverExif() {
        GridCell claimed = GridCell.of(1000, -2000);
        InsectRankName rankName = buildCommand(capturingVision).identify(portlandUpload(),
                new ImageMetadata(null, null), NaturalistName.of("pat"), null, claimed);

        assertThat(observationOf(rankName).area()).isEqualTo(claimed);
    }

    @Test
    void identify_nullArea_derivesTheCellFromExif() {
        InsectRankName rankName = buildCommand(capturingVision).identify(portlandUpload(),
                new ImageMetadata(null, null), NaturalistName.of("pat"), null, null);

        assertThat(observationOf(rankName).area()).isEqualTo(PORTLAND_CELL);
        assertThat(seenByVision.get().metadata().location()).isEqualTo(PORTLAND_SENTENCE);
    }

    @Test
    void identify_nullArea_andNoGps_leavesAreaNull_andContextAsTyped() {
        ImageUpload upload = ImageUpload.of(ImageFixtures.decodableJpeg());
        InsectRankName rankName = buildCommand(capturingVision).identify(upload,
                new ImageMetadata("Sacramento Valley, CA", null), NaturalistName.of("pat"), null, null);

        OrganismObservation<InsectObservationId, InsectRankName> observation = observationOf(rankName);
        assertThat(observation.area()).isNull();
        assertThat(observation.location()).isEqualTo("Sacramento Valley, CA");
        assertThat(seenByVision.get().metadata().location()).isEqualTo("Sacramento Valley, CA");
    }

    @Test
    void identify_storedImageCarriesNoMetadata() {
        InsectRankName rankName = buildCommand(capturingVision).identify(portlandUpload(),
                new ImageMetadata(null, null), NaturalistName.of("pat"), null, null);

        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image = query.images().forParentName(rankName).stream().toList().getFirst();
        StoredImage stored = store.read(InsectIdentificationCommandImpl.SPACE, image.resourceName()).orElseThrow();
        assertThat(ImageUpload.of(stored.readAllBytes()).gps()).isEmpty();
        assertThat(stored.readAllBytes()).isEqualTo(portlandUpload().withoutMetadata().bytes());
    }

    /**
     * An upload that sniffs as a JPEG but whose Exif {@code APP1} runs past the end strips to
     * {@code SOI} alone, which is no image: the identification is refused as an invalid upload
     * before anything is stored or sent to vision.
     */
    @Test
    void identify_refusesAnUploadThatStripsToANonImage() throws IOException {
        byte[] full = ImageFixtures.jpeg(ImageFixtures.app1Exif(ByteOrder.BIG_ENDIAN, null, 45.52, -122.68));
        ImageUpload upload = ImageUpload.of(Arrays.copyOf(full, 20));
        assertThat(upload.isValid()).isTrue();
        InsectCommand.IdentificationCommand cmd = buildCommand(capturingVision);

        assertThatThrownBy(() -> cmd.identify(upload, new ImageMetadata("Sacramento Valley, CA", null),
                NaturalistName.of("pat"), null, null))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(seenByVision.get()).as("vision is never called").isNull();
        assertThat(filesUnder(imageRoot)).as("nothing is stored").isEmpty();
    }

    @Test
    void identify_refusesAClaimedAreaOffTheLattice() throws IOException {
        InsectCommand.IdentificationCommand cmd = buildCommand(capturingVision);

        assertThatThrownBy(() -> cmd.identify(portlandUpload(), new ImageMetadata(null, null),
                NaturalistName.of("pat"), null, GridCell.of(2160, 0)))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(seenByVision.get()).as("vision is never called").isNull();
        assertThat(filesUnder(imageRoot)).as("nothing is stored").isEmpty();
    }

    @Test
    void locationContext_bothNull_isNull() {
        assertThat(InsectIdentificationCommandImpl.locationContext(null, null)).isNull();
    }

    @Test
    void identify_refusesAnUnstorablePhotoBeforeChargingTheBudget() throws IOException {
        // a PNG whose header declares 50000x50000: a valid ImageUpload the store cannot use
        ImageUpload bomb = ImageUpload.of(pngDeclaring(50_000, 50_000));
        AtomicInteger reservations = new AtomicInteger();
        IdentificationBudget counting = naturalist -> reservations.incrementAndGet();
        InsectCommand.IdentificationCommand cmd = buildCommand(Resilience.noOp(), counting, capturingVision);

        assertThatThrownBy(() -> cmd.identify(bomb, new ImageMetadata("Sacramento Valley, CA", null),
                NaturalistName.of("pat"), null, null))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(reservations.get()).as("the budget is never charged").isZero();
        assertThat(seenByVision.get()).as("vision is never called").isNull();
        assertThat(filesUnder(imageRoot)).as("nothing is stored").isEmpty();
    }

    /** A PNG whose IHDR declares {@code width x height} and whose IDAT is a stub: never decodable. */
    private static byte[] pngDeclaring(int width, int height) {
        byte[] ihdr = ByteBuffer.allocate(13).putInt(width).putInt(height).put((byte) 8).put((byte) 2)
                .put((byte) 0).put((byte) 0).put((byte) 0).array();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
        pngChunk(out, "IHDR", ihdr);
        pngChunk(out, "IDAT", new byte[]{0x78, (byte) 0x9C, 0x03, 0x00, 0x00, 0x00, 0x00, 0x01});
        pngChunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void pngChunk(ByteArrayOutputStream out, String type, byte[] data) {
        byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data);
        out.writeBytes(ByteBuffer.allocate(4).putInt(data.length).array());
        out.writeBytes(typeBytes);
        out.writeBytes(data);
        out.writeBytes(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
    }

    /**
     * {@link Resilience#noOp()} for every primitive except the store's {@code image.store.write} bulkhead, which always
     * refuses with {@link com.naturalist.resilience.BulkheadFullException}: an image store with no write permit free.
     */
    private static Resilience rejectingStoreWrites() {
        Resilience noOp = Resilience.noOp();
        String strategy = FilesystemImageStore.WRITE_STRATEGY;
        Bulkhead refusing = new Bulkhead() {
            @Override
            public <T> T execute(java.util.function.Supplier<T> supplier) {
                throw new com.naturalist.resilience.BulkheadFullException("Bulkhead full for strategy '" + strategy + "'", strategy);
            }

            @Override
            public void execute(Runnable runnable) {
                execute(() -> {
                    runnable.run();
                    return null;
                });
            }
        };
        return (Resilience) Proxy.newProxyInstance(Resilience.class.getClassLoader(), new Class<?>[]{Resilience.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("bulkhead") && strategy.equals(args[0])) return refusing;
                    try {
                        return method.invoke(noOp, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    /**
     * A PNG whose header reads but whose body does not decode passes the header-only {@code requireStorable} and is
     * refused by the store itself. The store runs before the budget, so the refused photo costs no identification: no
     * reservation, no usage event, no vision call and no file left behind.
     */
    @Test
    void identify_refusesAPhotoWhoseBodyDoesNotDecodeBeforeChargingTheBudget() throws IOException {
        ImageUpload corrupt = ImageUpload.of(ImageFixtures.corruptBodyPng());
        AtomicInteger reservations = new AtomicInteger();
        AtomicInteger refusalsRecorded = new AtomicInteger();
        IdentificationBudget recording = new IdentificationBudget() {
            @Override
            public void reserve(NaturalistName naturalist) {
                reservations.incrementAndGet();
            }

            @Override
            public void refused(NaturalistName naturalist) {
                refusalsRecorded.incrementAndGet();
            }
        };
        InsectCommand.IdentificationCommand cmd = buildCommand(Resilience.noOp(), recording, capturingVision);

        assertThatThrownBy(() -> cmd.identify(corrupt, new ImageMetadata("Sacramento Valley, CA", null),
                NaturalistName.of("pat"), null, null))
                .isInstanceOf(ImageRefusedException.class);

        assertThat(reservations.get()).as("the budget is never charged").isZero();
        assertThat(refusalsRecorded.get()).as("no usage event is written").isZero();
        assertThat(seenByVision.get()).as("vision is never called").isNull();
        assertThat(filesUnder(imageRoot)).as("nothing is stored").isEmpty();
    }

    /**
     * An image store with no write permit free refuses the store; the identification is refused {@code BUSY}, like a
     * full vision bulkhead, and the budget is never charged, vision never runs and nothing is stored.
     */
    @Test
    void identify_fullStoreWriteBulkhead_refusesBusyBeforeChargingTheBudget() throws IOException {
        store = new FilesystemImageStore(imageRoot, rejectingStoreWrites());
        AtomicInteger reservations = new AtomicInteger();
        IdentificationBudget counting = naturalist -> reservations.incrementAndGet();
        InsectCommand.IdentificationCommand cmd = buildCommand(Resilience.noOp(), counting, capturingVision);

        assertThatThrownBy(() -> cmd.identify(ImageUpload.of(JPEG), new ImageMetadata("Sacramento Valley, CA", null),
                NaturalistName.of("pat"), null, null))
                .isInstanceOfSatisfying(IdentificationRefused.class, refused ->
                        assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.BUSY));

        assertThat(reservations.get()).as("the budget is never charged").isZero();
        assertThat(seenByVision.get()).as("vision is never called").isNull();
        assertThat(filesUnder(imageRoot)).as("nothing is stored").isEmpty();
    }

    /**
     * The upload is stored before the budget is reserved, so a budget refusal deletes it again: the refusal is counted
     * once ({@code withinBudget}), never also as a failed catalogue, and no file is left behind.
     */
    @Test
    void identify_overBudget_deletesTheStoredUpload() throws IOException {
        IdentificationBudget exceeded = naturalist -> {
            throw new BudgetExceededException(LimitKind.DAILY, Instant.parse("2026-11-04T00:00:00Z"));
        };
        InsectCommand.IdentificationCommand cmd = buildCommand(Resilience.noOp(), exceeded, capturingVision);
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            assertThatThrownBy(() -> cmd.identify(ImageUpload.of(JPEG), new ImageMetadata("Sacramento Valley, CA", null),
                    NaturalistName.of("pat"), null, null))
                    .isInstanceOf(IdentificationRefused.class);

            Counter catalogued = meters.find("naturalist.invariant.check")
                    .tag("name", "InsectIdentificationCommandImpl.reserveStoreAndCatalogue.catalogue").counter();
            assertThat(catalogued == null ? 0.0 : catalogued.count())
                    .as("a budget refusal is not a failed catalogue").isZero();
        } finally {
            Metrics.removeRegistry(meters);
        }
        assertThat(seenByVision.get()).as("vision is never called").isNull();
        assertThat(filesUnder(imageRoot)).as("the stored upload is deleted").isEmpty();
    }
}
