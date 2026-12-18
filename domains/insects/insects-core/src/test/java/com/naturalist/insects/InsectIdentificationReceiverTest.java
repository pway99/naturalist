package com.naturalist.insects;

import com.naturalist.authority.eol.hierarchy.EolReleaseName;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.hierarchy.EolProvenance;
import com.naturalist.authority.eol.hierarchy.EolRank;
import com.naturalist.authority.eol.hierarchy.EolTaxonName;
import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.authority.eol.Eol;
import com.naturalist.library.CitationQuery;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.authority.AuthorityContent;
import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.AuthoritySource;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.ExternalAuthority;
import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.WebAddress;
import com.naturalist.events.DomainEvents;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Level;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.FollowUpTurn;
import com.naturalist.identification.IdentificationReceiver;
import com.naturalist.identification.PagePlacement;
import com.naturalist.identification.PlacedAnswer;
import com.naturalist.identification.ProposedAnswer;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.identification.ReceiverExtras;
import com.naturalist.library.CitationAssociationCollection;
import com.naturalist.library.CitationAssociationQuery;
import com.naturalist.library.CitationAssociation;
import com.naturalist.library.LibraryCommand;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.GridCell;
import com.naturalist.taxonomy.OrganismFeatureAssignment;
import com.naturalist.test.context.Wired;
import com.naturalist.textgeneration.TextGenerationService;
import com.naturalist.vision.ToolResult;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The insects receiver: the catalogue, enrichment, feature and citation cases moved from the old insects
 * identification command. The gates, the vision call, the alternatives and the location prompt are the shared
 * pipeline's, tested in identification-core.
 */
class InsectIdentificationReceiverTest {

    private static final String SAMPLE_EXTRAS = "{\"guilds\":[\"POLLINATOR\"],\"beneficial\":true}";

    /** The sample answer: a fabricated hover fly, identified to species. */
    private static final ProposedAnswer SAMPLE = new ProposedAnswer(
            new EolProposedLineage("Animalia", "Insecta", "Diptera", "Syrphidae", "Testus", "Testus fabricatus"),
            "SPECIES",
            "Fabricated Hover Fly",
            new Description(
                    "A tiny fly that hovers in the air like a helicopter.",
                    "The Fabricated Hover Fly is an imaginary species used for testing.",
                    "Testus fabricatus is a fictitious Syrphid fly created for test purposes.",
                    "T. fabricatus does not exist outside of unit tests."),
            List.of("hovering flight", "yellow-black banding", "large compound eyes"),
            0.85,
            "Distinctive test coloration with unmistakable fabricated wing venation",
            List.of(),
            "Hovering near test fixture",
            WebAddress.of("https://eol.org/pages/test-fabricatus"),
            null,
            Map.of("insect", SAMPLE_EXTRAS));

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectQuery query;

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

    /** The graph's receiver, after handing this test's stub authority to the insects context. */
    private InsectIdentificationReceiver receiver() {
        nte.context(InsectsTestContextInternal.class).fake(ExternalAuthority.class, STUB_AUTHORITY);
        return nte.get(InsectIdentificationReceiver.class);
    }

    private static PlacedAnswer placed(ProposedAnswer proposed) {
        return placed(proposed, "Sacramento Valley, CA", null);
    }

    private static PlacedAnswer placed(ProposedAnswer proposed, @Nullable String location, @Nullable GridCell area) {
        return new PlacedAnswer(proposed, null, NaturalistName.of("pat"), "the hover fly", null, location, area,
                Instant.parse("2026-12-15T10:00:00Z"));
    }

    /**
     * What the pipeline does with a receiver: the follow-up turn when it asks for one (answered by
     * {@code followUpReply}), then prepare and commit.
     */
    private static EntityRef keep(InsectIdentificationReceiver receiver, PlacedAnswer answer,
                                  @Nullable String followUpReply) {
        Optional<FollowUpTurn> turn = receiver.followUp(answer);
        String reply = turn.isPresent() ? followUpReply : null;
        return receiver.commit(receiver.prepare(answer, reply));
    }

    private static EntityRef keep(InsectIdentificationReceiver receiver, PlacedAnswer answer) {
        Optional<FollowUpTurn> turn = receiver.followUp(answer);
        assertThat(turn).as("no follow-up turn expected in this test").isEmpty();
        return receiver.commit(receiver.prepare(answer, null));
    }

    private static ProposedAnswer withRank(ProposedAnswer answer, String rank, EolProposedLineage lineage) {
        return new ProposedAnswer(lineage, rank, answer.commonName(), answer.description(), answer.features(),
                answer.confidence(), answer.evidence(), answer.alternatives(), answer.sightingNotes(),
                answer.referenceUrl(), answer.routingNote(), answer.extrasJson());
    }

    // ----- the receiver's configuration -----

    @Test
    void declaresTheInsectsDomainAnchorSpaceAndExpert() {
        IdentificationReceiver<CatalogIdentification> receiver = receiver();

        assertThat(receiver.domain()).isEqualTo(new InsectsDomain());
        assertThat(receiver.anchor()).isEqualTo("Insecta");
        assertThat(receiver.anchorAliases()).containsExactly("Insecta");
        assertThat(receiver.expertWord()).isEqualTo("entomologist");
        assertThat(receiver.alwaysExplainRouting()).isFalse();
    }

    @Test
    void extras_isTheInsectBlockOfGuildsAndBeneficial() throws Exception {
        ReceiverExtras extras = receiver().extras().orElseThrow();

        assertThat(extras.key()).isEqualTo("insect");
        assertThat(extras.schemaJson()).contains("\"guilds\"", "\"beneficial\"", "POLLINATOR", "KEYSTONE");
        assertThat(new ObjectMapper().readTree(extras.schemaJson()).isObject()).as("the block's properties, as an object").isTrue();
    }

    // ----- the catalogue -----

    @Test
    void identify_returnsRankNameAndPersistsEntities() {
        EntityRef landing = keep(receiver(), placed(SAMPLE));

        assertThat(landing).isEqualTo(new EntityRef(new InsectsDomain(), InsectSpeciesName.of("testus-fabricatus")));

        // Species persisted with parsed description
        InsectSpeciesName speciesName = InsectSpeciesName.of("testus-fabricatus");
        Optional<InsectSpeciesInfo> species = query.species().getByName(speciesName);
        assertThat(species).isPresent();
        assertThat(species.get().description().preschool()).contains("hovers in the air");

        // Parent ranks created
        assertThat(query.orders().getByName(InsectOrderName.of("diptera"))).isPresent();
        assertThat(query.families().getByName(InsectFamilyName.of("syrphidae"))).isPresent();
        assertThat(query.genera().getByName(InsectGenusName.of("testus"))).isPresent();

        // The pipeline keeps names and ranks only: no photo and no observation
        assertThat(query.images().forParentName(speciesName).stream().toList()).isEmpty();
        assertThat(query.observations().forNaturalist(NaturalistName.of("pat")).stream()
                .filter(o -> o.subject().equals(speciesName)).toList()).isEmpty();
    }

    @Test
    void identify_namesTheSpeciesFromItsTaxonomy() {
        EntityRef landing = keep(receiver(), placed(SAMPLE));

        assertThat(landing.name()).isEqualTo(InsectSpeciesName.of("testus-fabricatus"));
        assertThat(query.species().getByName(InsectSpeciesName.of("testus-fabricatus"))).isPresent();
        assertThat(query.species().getByName(InsectSpeciesName.of("testus-testus-fabricatus"))).isEmpty();
    }

    @Test
    void identify_namesAGenusFromItsTaxonomy() {
        ProposedAnswer genusAnswer = withRank(SAMPLE, "GENUS",
                new EolProposedLineage("Animalia", "Insecta", "Diptera", "Syrphidae", "Testus", null));

        EntityRef landing = keep(receiver(), placed(genusAnswer));

        assertThat(landing.name()).isEqualTo(InsectGenusName.of("testus"));
        assertThat(query.genera().getByName(InsectGenusName.of("testus"))).isPresent();
    }

    @Test
    void identify_aSpeciesAnswerMissingItsEpithet_isRefusedAndWritesNothing() {
        ProposedAnswer noEpithet = withRank(SAMPLE, "SPECIES",
                new EolProposedLineage("Animalia", "Insecta", "Diptera", "Syrphidae", "Testus", null));
        InsectIdentificationReceiver receiver = receiver();

        assertThatThrownBy(() -> receiver.prepare(placed(noEpithet), null))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(query.genera().getByName(InsectGenusName.of("testus"))).isEmpty();
    }

    @Test
    void identify_aBinomialUnderAnotherGenus_isRefusedAndWritesNothing() {
        ProposedAnswer misplaced = withRank(SAMPLE, "SPECIES",
                new EolProposedLineage("Animalia", "Insecta", "Diptera", "Syrphidae", "Testus", "Papilio philenor"));
        InsectIdentificationReceiver receiver = receiver();

        assertThatThrownBy(() -> receiver.prepare(placed(misplaced), null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("binomialStartsWithGenus");

        assertThat(nte.counts().violations("InsectIdentificationReceiver.prepare.binomialStartsWithGenus")).hasSize(1);
        assertThat(query.genera().getByName(InsectGenusName.of("testus"))).isEmpty();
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
     * from the same answer -- so the model reports the exact same three feature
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
        // The FIRST keep mints the sample's three feature values, so the SECOND finds them as exact-match
        // candidates and (correctly) asks for the follow-up turn. The scripted reply is an EMPTY resolution --
        // the model reuses nothing -- so every value falls through to mint + save(), exactly the exact-string
        // save()-reconciliation path this test documents.
        InsectIdentificationReceiver receiver = receiver();

        keep(receiver, placed(SAMPLE), "{\"resolutions\":[]}");

        InsectFeatureTestEntitySource featureSource = nte.getNamed(InsectFeatureTestEntitySource.class);
        InsectFeatureAssignmentTestEntitySource assignmentSource = nte.getNamed(InsectFeatureAssignmentTestEntitySource.class);
        long featureCountAfterFirst = featureSource.entityStream().count();
        long assignmentCountAfterFirst = assignmentSource.entityStream().count();
        assertThat(featureCountAfterFirst).isGreaterThanOrEqualTo(3);

        // Same answer -> the exact same three feature strings again.
        keep(receiver, placed(SAMPLE), "{\"resolutions\":[]}");

        assertThat(featureSource.entityStream().count()).isEqualTo(featureCountAfterFirst);
        assertThat(assignmentSource.entityStream().count()).isEqualTo(assignmentCountAfterFirst);

        Set<InsectFeatureId> persistedFeatureIds = featureSource.entityStream()
                .map(InsectFeature::id)
                .collect(Collectors.toSet());
        assertThat(assignmentSource.entityStream().map(OrganismFeatureAssignment::featureId))
                .as("every assignment's featureId must resolve to a persisted InsectFeature -- "
                        + "no dangling FK left over from save()'s id reconciliation")
                .allMatch(persistedFeatureIds::contains);
    }

    /**
     * A rank identified again proposes features it already carries. The receiver prepares no feature and no
     * assignment for them, so the transaction never saves a (feature, rank) pair the store already holds; the
     * Postgres store refuses that pair on its unique index and the whole identification rolls back.
     */
    @Test
    void prepare_aRankAlreadyCarryingTheProposedFeatures_preparesNoFeatureAndNoAssignmentForThem() {
        InsectIdentificationReceiver receiver = receiver();
        keep(receiver, placed(SAMPLE), "{\"resolutions\":[]}");

        PlacedAnswer again = placed(SAMPLE);
        receiver.followUp(again);
        CatalogIdentification prepared = receiver.prepare(again, "{\"resolutions\":[]}");

        assertThat(prepared.newFeatures()).isEmpty();
        assertThat(prepared.featureAssignments()).isEmpty();
    }

    // ----- reuse-aware feature resolution (search + optional follow-up turn) -----

    /**
     * (a) No proposed feature resembles any existing feature, so there is no follow-up turn. All three sample
     * feature values are minted fresh.
     */
    @Test
    void identify_noSimilarCandidates_mintsAllFeaturesNew_noFollowUp() {
        InsectFeatureTestEntitySource featureSource = nte.getNamed(InsectFeatureTestEntitySource.class);
        long before = featureSource.entityStream().count();

        keep(receiver(), placed(SAMPLE));

        assertThat(featureSource.entityStream().count()).isEqualTo(before + 3);
        assertThat(featureSource.entityStream().map(InsectFeature::value).toList())
                .contains("hovering flight", "yellow-black banding", "large compound eyes");
    }

    /**
     * The follow-up turn hands the model each proposed value that has similar existing features, with those
     * candidates, and asks it to resolve them with the {@code resolve_features} tool.
     */
    @Test
    void followUp_offersTheCandidatesOfEachSimilarValue() {
        nte.getNamed(InsectFeatureTestEntitySource.class)
                .insert(InsectFeature.of(InsectFeatureId.create(), "hovering flight pattern"));

        FollowUpTurn turn = receiver().followUp(placed(SAMPLE)).orElseThrow();

        assertThat(turn.toolResultJson())
                .contains("\"proposed\":\"hovering flight\"")
                .contains("hovering flight pattern");
        assertThat(turn.nextTool().name()).isEqualTo("resolve_features");
        assertThat(turn.nextTool().parametersJson()).contains("\"resolutions\"");
    }

    /**
     * (b) The model resolves a proposed value to an existing (near-variant) feature: the
     * assignment for that value links to the EXISTING feature id and NO new feature row is
     * minted for it. The seeded {@code "hovering flight pattern"} is a Jaccard near-variant
     * of the sample's {@code "hovering flight"}, so the search surfaces it and the follow-up turn runs;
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
        keep(receiver(), placed(SAMPLE), turn2);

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
     * (c) Candidates exist (the follow-up turn runs) but the model marks the proposed value {@code new};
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
        keep(receiver(), placed(SAMPLE), turn2);

        // All three sample values minted fresh; the seeded near-variant untouched.
        assertThat(featureSource.entityStream().count()).isEqualTo(before + 3);
        assertThat(featureSource.entityStream().map(InsectFeature::value).toList())
                .contains("hovering flight", "hovering flight pattern");
    }

    // ----- citations -----

    /** As production's EOL authority: every name it is asked about cites one EOL page, under {@link Eol#SOURCE}. */
    private static final EolPageId TESTUS_PAGE = EolPageId.of("900000004");

    @Test
    void pageCitation_isTheCitationTheIdentificationPathWrites() {
        nte.context(InsectsTestContextInternal.class).fake(ExternalAuthority.class, new ExternalAuthority() {
            @Override
            public AuthoritySource source() {
                return Eol.SOURCE;
            }

            @Override
            public Set<AuthorityReference> lookup(EntityName subject) {
                return Set.of(new AuthorityReference(Eol.SOURCE, Eol.deepLink(TESTUS_PAGE)));
            }

            @Override
            public AuthorityContent fetchContent(AuthorityReference ref) {
                return new AuthorityContent(ref, "Stub content");
            }
        });
        InsectIdentificationReceiver receiver = nte.get(InsectIdentificationReceiver.class);
        EntityRef landed = keep(receiver, placed(SAMPLE));
        EolTaxon testus = new EolTaxon(EolTaxonName.fromTaxonId("EOL-000900000004"), null, "Testus fabricatus",
                "Testus fabricatus", null, EolRank.of("species"), TESTUS_PAGE, null,
                new EolProvenance("dh-3-2", "EOL", null));
        EolPlacement placement = new EolPlacement(testus, EolLineage.of(List.of(testus)), List.of(),
                EolReleaseName.of("dh-3-2"));

        OnlineSource cited = receiver.pageCitation(landed, placement);

        assertThat(cited.name()).isEqualTo(CitationName.of("eol-testus-fabricatus"));
        assertThat(nte.get(CitationQuery.class).getByName(cited.name()))
                .as("the identification path wrote the same citation").contains(cited);
    }

    @Test
    void identify_persistsCitationAssociationWhenCitationAlreadyExists() {
        InsectIdentificationReceiver receiver = receiver();

        // Pre-seed the deterministic citation slug the receiver derives for the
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

        keep(receiver, placed(SAMPLE));

        CitationAssociationCollection associations = nte.get(CitationAssociationQuery.class).findByCitationName(citationName);
        assertThat(associations.size()).isEqualTo(1);
    }

    // ----- new parent ranks: saved as placeholders, described in the background -----

    /** A Californian mantis: EOL's hierarchy holds Mantodea, Mantidae and Stagmomantis, the catalogue none of them. */
    private static final EolProposedLineage MANTIS = new EolProposedLineage("Animalia", "Insecta", "Mantodea",
            "Mantidae", "Stagmomantis", "Stagmomantis californica");

    @Test
    void newParents_areSavedAsPlaceholders_andPublishedOnce() {
        List<String> textCalls = new ArrayList<String>();
        nte.context(InsectsTestContextInternal.class).fake(TextGenerationService.class, (tool, system, user) -> {
            textCalls.add(user);
            return new ToolResult("describe_taxon", "{}");
        });
        List<InsectRanksToDescribe> published = new ArrayList<InsectRanksToDescribe>();
        nte.get(DomainEvents.class).subscribe(InsectRanksToDescribe.class, published::add);

        keep(receiver(), placed(withRank(SAMPLE, "SPECIES", MANTIS)));

        assertThat(RankDescriptionWriter.isPlaceholder(
                query.families().getByName(InsectFamilyName.of("mantidae")).orElseThrow().description())).isTrue();
        assertThat(RankDescriptionWriter.isPlaceholder(
                query.genera().getByName(InsectGenusName.of("stagmomantis")).orElseThrow().description())).isTrue();
        assertThat(published).singleElement().satisfies(event -> assertThat(event.ranks()).containsExactlyInAnyOrder(
                InsectOrderName.of("mantodea"), InsectFamilyName.of("mantidae"), InsectGenusName.of("stagmomantis")));
        assertThat(textCalls).as("no text generation during the request").isEmpty();
    }

    @Test
    void identify_placedByEol_writesEachNewRanksPage() {
        EolPlacement placement = nte.get(EolHierarchyQuery.class).taxa().place(MANTIS);
        PlacedAnswer answer = new PlacedAnswer(withRank(SAMPLE, "SPECIES", MANTIS), placement,
                NaturalistName.of("pat"), "the mantis", null, null, null, Instant.parse("2026-12-15T10:00:00Z"));

        keep(receiver(), answer);

        assertThat(query.species().getByName(InsectSpeciesName.of("stagmomantis-californica")).orElseThrow().eolPage())
                .as("the identified rank").isEqualTo(EolPageId.of("396549"));
        assertThat(query.genera().getByName(InsectGenusName.of("stagmomantis")).orElseThrow().eolPage())
                .as("each new parent").isEqualTo(EolPageId.of("50565"));
        assertThat(query.families().getByName(InsectFamilyName.of("mantidae")).orElseThrow().eolPage())
                .isEqualTo(EolPageId.of("418"));
        assertThat(query.orders().getByName(InsectOrderName.of("mantodea")).orElseThrow().eolPage())
                .isEqualTo(EolPageId.of("416"));
    }

    @Test
    void identify_notPlacedByEol_writesNoPage() {
        keep(receiver(), placed(withRank(SAMPLE, "SPECIES", MANTIS)));

        assertThat(query.species().getByName(InsectSpeciesName.of("stagmomantis-californica")).orElseThrow().eolPage())
                .isNull();
        assertThat(query.orders().getByName(InsectOrderName.of("mantodea")).orElseThrow().eolPage()).isNull();
    }

    @Test
    void cataloguedDescribedParents_publishNothing() {
        List<String> textCalls = new ArrayList<String>();
        nte.context(InsectsTestContextInternal.class).fake(TextGenerationService.class, (tool, system, user) -> {
            textCalls.add(user);
            return new ToolResult("describe_taxon", "{}");
        });
        InsectIdentificationReceiver receiver = receiver();
        keep(receiver, placed(SAMPLE));
        // the genus the first identification saved as a placeholder has since been described
        InsectGenusInfo testus = query.genera().getByName(InsectGenusName.of("testus")).orElseThrow();
        nte.get(InsectCommand.class).genera().update(testus.withDescription(SAMPLE.description()));
        List<InsectRanksToDescribe> published = new ArrayList<InsectRanksToDescribe>();
        nte.get(DomainEvents.class).subscribe(InsectRanksToDescribe.class, published::add);

        keep(receiver, placed(SAMPLE), "{\"resolutions\":[]}");

        assertThat(published).isEmpty();
        assertThat(textCalls).isEmpty();
    }

    @Test
    void cataloguedPlaceholderParent_isQueuedAgain() {
        InsectIdentificationReceiver receiver = receiver();
        keep(receiver, placed(SAMPLE));
        assertThat(RankDescriptionWriter.isPlaceholder(
                query.genera().getByName(InsectGenusName.of("testus")).orElseThrow().description())).isTrue();
        List<InsectRanksToDescribe> published = new ArrayList<InsectRanksToDescribe>();
        nte.get(DomainEvents.class).subscribe(InsectRanksToDescribe.class, published::add);

        keep(receiver, placed(SAMPLE), "{\"resolutions\":[]}");

        assertThat(published).singleElement().satisfies(event -> assertThat(event.ranks())
                .containsExactly(InsectGenusName.of("testus")));
    }

    @Test
    void identifiedCataloguedPlaceholderRank_isQueued() {
        InsectIdentificationReceiver receiver = receiver();
        // Syrphidae is catalogued; here it still holds the placeholder, as Vespidae did
        InsectFamilyInfo syrphidae = query.families().getByName(InsectFamilyName.of("syrphidae")).orElseThrow();
        nte.get(InsectCommand.class).families()
                .update(syrphidae.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));
        List<InsectRanksToDescribe> published = new ArrayList<InsectRanksToDescribe>();
        nte.get(DomainEvents.class).subscribe(InsectRanksToDescribe.class, published::add);
        ProposedAnswer family = withRank(SAMPLE, "FAMILY",
                new EolProposedLineage("Animalia", "Insecta", "Diptera", "Syrphidae", null, null));

        keep(receiver, placed(family), "{\"resolutions\":[]}");

        assertThat(published).singleElement().satisfies(event -> assertThat(event.ranks())
                .containsExactly(InsectFamilyName.of("syrphidae")));
    }

    @Test
    void newIdentifiedRank_underCataloguedParents_publishesNothing() {
        // the fake is handed over before the receiver is built: the receiver's page describer takes the model
        List<String> textCalls = new ArrayList<String>();
        nte.context(InsectsTestContextInternal.class).fake(TextGenerationService.class, (tool, system, user) -> {
            textCalls.add(user);
            return new ToolResult("describe_taxon", "{}");
        });
        InsectIdentificationReceiver receiver = receiver();
        keep(receiver, placed(SAMPLE));
        List<InsectRanksToDescribe> published = new ArrayList<InsectRanksToDescribe>();
        nte.get(DomainEvents.class).subscribe(InsectRanksToDescribe.class, published::add);
        ProposedAnswer newGenus = withRank(SAMPLE, "GENUS",
                new EolProposedLineage("Animalia", "Insecta", "Diptera", "Syrphidae", "Newgenus", null));

        keep(receiver, placed(newGenus), "{\"resolutions\":[]}");

        assertThat(query.genera().getByName(InsectGenusName.of("newgenus"))).isPresent();
        assertThat(published).isEmpty();
        assertThat(textCalls).isEmpty();
    }

    // ----- cataloguing an EOL page a naturalist named -----

    private static final String WRITTEN = """
            {"descriptionPreschool": "A paper wasp.", "descriptionElementary": "e",
             "descriptionSecondary": "s", "descriptionUniversity": "u", "features": ["golden bands"]}
            """;

    private static final InsectSpeciesName AURIFER = InsectSpeciesName.of("polistes-aurifer");

    /** EOL's placement of a page, as the identification pipeline reads it: the page's taxon and its lineage. */
    private EolPlacement page(String pageId) {
        EolHierarchyQuery hierarchy = nte.get(EolHierarchyQuery.class);
        EolPageId page = EolPageId.of(pageId);
        return new EolPlacement(hierarchy.taxa().byPageId(page).orElseThrow(),
                hierarchy.taxa().lineage(page).orElseThrow(), List.of(),
                hierarchy.releases().current().orElseThrow().name());
    }

    /** The caller's reservation, where a test does not watch it. */
    private static final Runnable NO_CHARGE = () -> {
    };

    private static PagePlacement byPat(EolPlacement placement) {
        return new PagePlacement(placement, NaturalistName.of("pat"));
    }

    /** The graph's receiver, with a model that writes descriptions and records each prompt. */
    private InsectIdentificationReceiver writingReceiver(List<String> prompts) {
        nte.context(InsectsTestContextInternal.class).fake(TextGenerationService.class, (tool, system, user) -> {
            prompts.add(user);
            return new ToolResult("describe_taxon", WRITTEN);
        });
        return receiver();
    }

    @Test
    void speciesUnderCataloguedGenus_createsNoEolFamily() {
        InsectIdentificationReceiver receiver = writingReceiver(new ArrayList<String>());

        EntityRef landing = receiver.commit(receiver.prepare(byPat(page("985049")), NO_CHARGE));

        assertThat(landing).isEqualTo(new EntityRef(new InsectsDomain(), AURIFER));
        assertThat(query.families().getByName(InsectFamilyName.of("eumenidae"))).isEmpty();
        assertThat(query.species().getByName(AURIFER).orElseThrow().genusName())
                .isEqualTo(InsectGenusName.of("polistes"));
        assertThat(query.genera().getByName(InsectGenusName.of("polistes")).orElseThrow().familyName())
                .isEqualTo(InsectFamilyName.of("vespidae"));
    }

    @Test
    void pageSpecies_writesThePageItNamed_andEachNewParentsPage() {
        InsectIdentificationReceiver receiver = writingReceiver(new ArrayList<String>());

        receiver.commit(receiver.prepare(byPat(page("396549")), NO_CHARGE));

        assertThat(query.species().getByName(InsectSpeciesName.of("stagmomantis-californica")).orElseThrow().eolPage())
                .as("the page the naturalist named").isEqualTo(EolPageId.of("396549"));
        assertThat(query.genera().getByName(InsectGenusName.of("stagmomantis")).orElseThrow().eolPage())
                .isEqualTo(EolPageId.of("50565"));
        assertThat(query.families().getByName(InsectFamilyName.of("mantidae")).orElseThrow().eolPage())
                .isEqualTo(EolPageId.of("418"));
        assertThat(query.orders().getByName(InsectOrderName.of("mantodea")).orElseThrow().eolPage())
                .isEqualTo(EolPageId.of("416"));
    }

    @Test
    void pageSpecies_hasNoCommonName_andNoFeatures() {
        InsectIdentificationReceiver receiver = writingReceiver(new ArrayList<String>());

        CatalogIdentification prepared = receiver.prepare(byPat(page("985049")), NO_CHARGE);
        receiver.commit(prepared);

        assertThat(prepared.newFeatures()).isEmpty();
        assertThat(prepared.featureAssignments()).isEmpty();
        assertThat(query.species().getByName(AURIFER).orElseThrow().commonNames()).isEmpty();
        assertThat(nte.getNamed(InsectFeatureAssignmentTestEntitySource.class).entityStream()
                .filter(assignment -> assignment.rankName().equals(AURIFER)).toList()).isEmpty();
    }

    @Test
    void pageSpecies_describedInline_notQueued() {
        List<String> prompts = new ArrayList<String>();
        InsectIdentificationReceiver receiver = writingReceiver(prompts);
        // Polistes is catalogued; here it still holds the placeholder, so the page's write queues it, and the event
        // is published: the species must be absent from a published event, not merely from one never sent
        InsectGenusInfo polistes = query.genera().getByName(InsectGenusName.of("polistes")).orElseThrow();
        nte.get(InsectCommand.class).genera().update(polistes.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));
        List<InsectRanksToDescribe> published = new ArrayList<InsectRanksToDescribe>();
        nte.get(DomainEvents.class).subscribe(InsectRanksToDescribe.class, published::add);

        CatalogIdentification prepared = receiver.prepare(byPat(page("985049")), NO_CHARGE);
        receiver.commit(prepared);

        Description description = query.species().getByName(AURIFER).orElseThrow().description();
        assertThat(RankDescriptionWriter.isPlaceholder(description)).isFalse();
        assertThat(description.preschool()).isEqualTo("A paper wasp.");
        assertThat(prompts).as("one text-generation call, for the species").singleElement()
                .satisfies(prompt -> assertThat(prompt).startsWith("Taxon: Polistes aurifer"));
        assertThat(prepared.ranksToDescribe()).containsExactly(InsectGenusName.of("polistes"));
        assertThat(published).singleElement().satisfies(event -> assertThat(event.ranks())
                .containsExactly(InsectGenusName.of("polistes")));
    }

    // ----- the caller's budget: run once, immediately before the one description call -----

    @Test
    void pagePrepare_runsBeforeModelCallOnce_beforeTheDescriptionCall() {
        List<String> calls = new ArrayList<String>();
        nte.context(InsectsTestContextInternal.class).fake(TextGenerationService.class, (tool, system, user) -> {
            calls.add("model");
            return new ToolResult("describe_taxon", WRITTEN);
        });
        InsectIdentificationReceiver receiver = receiver();

        receiver.commit(receiver.prepare(byPat(page("985049")), () -> calls.add("charge")));

        assertThat(calls).containsExactly("charge", "model");
    }

    @Test
    void pageRefusedOnItsData_neverRunsBeforeModelCall() {
        List<String> prompts = new ArrayList<String>();
        InsectIdentificationReceiver receiver = writingReceiver(prompts);
        List<String> charges = new ArrayList<String>();
        // the page's binomial outside its genus: a data refusal, before any model call
        EolPlacement real = page("985049");
        List<EolLineage.Step> steps = new ArrayList<EolLineage.Step>(real.lineage().steps());
        EolLineage.Step species = steps.getLast();
        steps.set(steps.size() - 1, new EolLineage.Step(species.taxon(), species.pageId(), "Vespa aurifer",
                species.rank(), species.landmark()));
        EolPlacement outsideItsGenus = new EolPlacement(real.placed(), new EolLineage(steps), real.findings(),
                real.release());

        assertThatThrownBy(() -> receiver.prepare(byPat(outsideItsGenus), () -> charges.add("charge")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("binomialStartsWithGenus");

        assertThat(charges).as("nothing charged").isEmpty();
        assertThat(prompts).isEmpty();
    }

    // ----- a name built from EOL's canonical name is observed before it is read (J4) -----

    /** Page 985049 with its species step spelled {@code spelling}, as EOL might spell a name the catalogue cannot. */
    private EolPlacement speciesSpelled(String spelling) {
        EolPlacement real = page("985049");
        List<EolLineage.Step> steps = new ArrayList<EolLineage.Step>(real.lineage().steps());
        EolLineage.Step species = steps.getLast();
        steps.set(steps.size() - 1, new EolLineage.Step(species.taxon(), species.pageId(), spelling,
                species.rank(), species.landmark()));
        return new EolPlacement(real.placed(), new EolLineage(steps), real.findings(), real.release());
    }

    @Test
    void catalogued_aNameTheCatalogueCannotSlug_isRefusedUnderTheReceiver() {
        EolPlacement accented = speciesSpelled("Polistes aur\u00effer");

        assertThatThrownBy(() -> receiver().catalogued(accented))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageName");

        assertThat(nte.counts().violations("InsectIdentificationReceiver.catalogued.pageName"))
                .singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo(Level.ERROR.tagValue()));
    }

    @Test
    void pagePrepare_aNameTheCatalogueCannotSlug_isRefusedBeforeTheModelCall() {
        List<String> prompts = new ArrayList<String>();
        InsectIdentificationReceiver receiver = writingReceiver(prompts);
        List<String> charges = new ArrayList<String>();

        assertThatThrownBy(() -> receiver.prepare(byPat(speciesSpelled("Polistes aur\u00effer")),
                () -> charges.add("charge")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageName");

        assertThat(charges).as("nothing charged").isEmpty();
        assertThat(prompts).isEmpty();
        assertThat(nte.counts().violations("InsectIdentificationReceiver.prepare.pageName")).hasSize(1);
    }

    @Test
    void budgetRefusal_makesNoTextGenerationCall() {
        List<String> prompts = new ArrayList<String>();
        InsectIdentificationReceiver receiver = writingReceiver(prompts);
        IllegalStateException overBudget = new IllegalStateException("over budget");

        assertThatThrownBy(() -> receiver.prepare(byPat(page("985049")), () -> {
            throw overBudget;
        })).isSameAs(overBudget);

        assertThat(prompts).isEmpty();
        assertThat(query.species().getByName(AURIFER)).isEmpty();
    }

    // ----- one name for the identified rank: catalogued finds what prepare created -----

    @Test
    void catalogued_findsTheSpeciesAPageCreated_evenWhenItsCanonicalNameCarriesASubgenus() {
        InsectIdentificationReceiver receiver = writingReceiver(new ArrayList<String>());
        EolPlacement real = page("985049");
        EolTaxon taxon = real.placed();
        // EOL spells some species with their subgenus; the catalogue names a species by genus and epithet
        EolPlacement subgenus = new EolPlacement(new EolTaxon(taxon.name(), taxon.parent(), taxon.scientificName(),
                "Polistes (Aphanilopterus) aurifer", taxon.authorship(), taxon.rank(), taxon.pageId(),
                taxon.landmark(), taxon.provenance()), real.lineage(), real.findings(), real.release());

        EntityRef landed = receiver.commit(receiver.prepare(byPat(subgenus), NO_CHARGE));

        assertThat(landed).isEqualTo(new EntityRef(new InsectsDomain(), AURIFER));
        assertThat(receiver.catalogued(subgenus)).contains(landed);
    }

    // ----- the EOL page's citation: eol-<rank>, unless that name cites another page -----

    private OnlineSource citationOfAurifer(InsectIdentificationReceiver receiver) {
        return receiver.pageCitation(new EntityRef(new InsectsDomain(), AURIFER), page("985049"));
    }

    @Test
    void pageCitation_noCitationOfThatName_isEolRank() {
        OnlineSource cited = citationOfAurifer(receiver());

        assertThat(cited.name()).isEqualTo(CitationName.of("eol-polistes-aurifer"));
        assertThat(cited.authorityReference().url()).isEqualTo(Eol.deepLink(EolPageId.of("985049")));
    }

    @Test
    void pageCitation_sameNameCitesThisPage_isEolRank() {
        nte.get(LibraryCommand.class).citations().insert(Eol.citation(CitationName.of("eol-polistes-aurifer"),
                EolPageId.of("985049"), "Polistes aurifer -- EOL", null, null, null));

        OnlineSource cited = citationOfAurifer(receiver());

        assertThat(cited.name()).isEqualTo(CitationName.of("eol-polistes-aurifer"));
    }

    @Test
    void pageCitation_sameNameCitesAnotherPage_carriesThePageId() {
        nte.get(LibraryCommand.class).citations().insert(Eol.citation(CitationName.of("eol-polistes-aurifer"),
                EolPageId.of("31072"), "Polistes -- EOL", null, null, null));

        OnlineSource cited = citationOfAurifer(receiver());

        assertThat(cited.name()).isEqualTo(CitationName.of("eol-polistes-aurifer-985049"));
        assertThat(cited.authorityReference().url()).isEqualTo(Eol.deepLink(EolPageId.of("985049")));
        assertThat(nte.counts().violations("InsectIdentificationReceiver.pageCitation.rankCitationNameFree"))
                .hasSize(1);
    }

    @Test
    void pageSpecies_factsItsDescriptionStates_areCitedOnTheSpecies() {
        InsectIdentificationReceiver receiver = writingReceiver(new ArrayList<String>());
        EntityRef species = new EntityRef(new InsectsDomain(), AURIFER);
        CitationAssociationQuery associations = nte.get(CitationAssociationQuery.class);

        CatalogIdentification prepared = receiver.prepare(byPat(page("985049")), NO_CHARGE);
        assertThat(associations.findBySubject(species).stream().toList())
                .as("nothing is cited before the write").isEmpty();
        receiver.commit(prepared);

        assertThat(prepared.factCitations()).as("page 985049 has TraitBank facts").isNotEmpty();
        List<CitationAssociation> cited = associations.findBySubject(species).stream().toList();
        assertThat(cited).extracting(CitationAssociation::citationName)
                .containsExactlyInAnyOrderElementsOf(prepared.factCitations().stream().map(OnlineSource::name).toList());
        assertThat(cited).allSatisfy(association ->
                assertThat(association.note()).isEqualTo(InsectRankDescriber.FACT_NOTE));
    }

    @Test
    void catalogued_returnsHeldRank() {
        Optional<EntityRef> held = receiver().catalogued(page("31072"));

        assertThat(held).contains(new EntityRef(new InsectsDomain(), InsectGenusName.of("polistes")));
    }

    @Test
    void catalogued_emptyForNewRank() {
        assertThat(receiver().catalogued(page("985049"))).isEmpty();
    }

    @Test
    void pageOfUnsupportedRank_refused() {
        InsectIdentificationReceiver receiver = receiver();
        PagePlacement vespoidea = byPat(page("698"));

        assertThatThrownBy(() -> receiver.prepare(vespoidea, NO_CHARGE))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("identifiableRank");

        assertThat(nte.counts().violations("InsectIdentificationReceiver.prepare.identifiableRank")).hasSize(1);
    }
}
