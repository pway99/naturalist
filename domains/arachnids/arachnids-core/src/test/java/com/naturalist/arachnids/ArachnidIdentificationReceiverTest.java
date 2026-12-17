package com.naturalist.arachnids;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.EolRankFacts;
import com.naturalist.authority.eol.EolRankSource;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.authority.eol.hierarchy.EolProvenance;
import com.naturalist.authority.eol.hierarchy.EolRank;
import com.naturalist.authority.eol.hierarchy.EolReleaseName;
import com.naturalist.authority.eol.hierarchy.EolTaxon;
import com.naturalist.authority.eol.hierarchy.EolTaxonName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.clades.CladeName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.identification.PlacedAnswer;
import com.naturalist.library.LibraryCommand;
import com.naturalist.library.TreeOfLifeQuery;
import com.naturalist.identification.ProposedAnswer;
import com.naturalist.identification.ReceiverExtras;
import com.naturalist.library.CitationAssociationQuery;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MeterNames;
import com.naturalist.test.context.Wired;
import com.naturalist.textgeneration.TextGenerationService;
import com.naturalist.vision.ToolResult;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The arachnids receiver: names from EOL's lineage (or the model's), the new ranks a batched existence read leaves,
 * the required hunting strategy (cut to the order without one), the new order's clade, and EOL citations.
 *
 * <p>The EOL family here, {@code Testomisidae}, is a test-only name, so the family is new to the catalogue; Araneae is
 * in the seed. The model's own names differ from EOL's on purpose, to show which are kept.
 */
class ArachnidIdentificationReceiverTest {

    private static final EolProvenance PROVENANCE = new EolProvenance("dh-3-2", "EOL", null);

    private static final Description MODEL_DESCRIPTION = new Description(
            "A white spider that hides on flowers.",
            "It waits on a flower and grabs the insects that visit.",
            "A crab spider that ambushes pollinators and can change colour.",
            "A thomisid ambush predator of flower visitors, able to shift between white and yellow.");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    ArachnidQuery query;

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();

    @BeforeEach
    void bindMeters() {
        Metrics.addRegistry(meters);
    }

    @AfterEach
    void unbindMeters() {
        Metrics.removeRegistry(meters);
    }

    // ----- the receiver's configuration -----

    @Test
    void declaresTheArachnidsDomainAnchorSpaceAndExpert() throws Exception {
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));

        assertThat(receiver.domain()).isEqualTo(new ArachnidsDomain());
        assertThat(receiver.anchor()).isEqualTo("Arachnida");
        assertThat(receiver.anchorAliases()).containsExactly("Arachnida");
        assertThat(receiver.expertWord()).isEqualTo("arachnologist");
        assertThat(receiver.alwaysExplainRouting()).isTrue();
        assertThat(receiver.followUp(placed(proposing(spiderLineage(), Map.of()), null))).isEmpty();
        ReceiverExtras extras = receiver.extras().orElseThrow();
        assertThat(extras.key()).isEqualTo("arachnid");
        List<String> constants = new ArrayList<String>();
        new ObjectMapper().readTree(extras.schemaJson()).get("huntingStrategy").get("enum")
                .forEach(node -> constants.add(node.asText()));
        assertThat(constants).containsExactly("ACTIVE_PURSUIT", "AMBUSH", "WEB_BUILDER", "BURROW_AMBUSH");
    }

    // ----- names -----

    @Test
    void prepare_misumenaVatia_newFamilyGenusSpecies_namesFromEol() {
        List<String> prompts = new ArrayList<String>();
        ArachnidIdentificationReceiver receiver = receiver(describing(null, prompts));

        ArachnidCatalogIdentification prepared = receiver.prepare(placed(
                proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"AMBUSH\"}")),
                misumenaPlacement("1153", "900000002", "900000003")), null);

        ArachnidSpeciesName species = ArachnidSpeciesName.of("misumena-vatia");
        assertThat(prepared.newOrder()).as("Araneae is in the catalogue").isNull();
        assertThat(prepared.newFamily().name()).isEqualTo(ArachnidFamilyName.of("testomisidae"));
        assertThat(prepared.newFamily().orderName()).isEqualTo(ArachnidOrderName.of("araneae"));
        assertThat(prepared.newFamily().huntingStrategy()).as("the model's arachnid block")
                .isEqualTo(HuntingStrategy.AMBUSH);
        assertThat(prepared.newFamily().description().preschool()).isEqualTo("A written Testomisidae.");
        assertThat(prepared.newGenus().name()).isEqualTo(ArachnidGenusName.of("misumena"));
        assertThat(prepared.newGenus().familyName()).isEqualTo(ArachnidFamilyName.of("testomisidae"));
        assertThat(prepared.newSpecies().name()).isEqualTo(species);
        assertThat(prepared.newSpecies().genusName()).isEqualTo(ArachnidGenusName.of("misumena"));
        assertThat(prepared.newSpecies().description()).as("the identified rank is the model's")
                .isEqualTo(MODEL_DESCRIPTION);
        assertThat(prepared.newSpecies().commonNames()).containsExactly(CommonName.of("Goldenrod Crab Spider"));
        assertThat(prepared.identified()).isEqualTo(species);
        assertThat(prompts).as("the family and the genus are described, each from its EOL lineage")
                .hasSize(2)
                .first().satisfies(prompt -> assertThat(prompt)
                .startsWith("Taxon: Testomisidae")
                .contains("Arachnida (class) > Araneae (order) > Testomisidae (family)"));
    }

    @Test
    void prepare_modelCalledItInsect_extrasEmpty_huntingStrategyFromDescriptionCall() {
        List<String> prompts = new ArrayList<String>();
        ArachnidIdentificationReceiver receiver = receiver(describing("AMBUSH", prompts));
        EolProposedLineage insect = new EolProposedLineage("Animalia", "Insecta", "Hemiptera", "Reduviidae",
                "Phymata", "Phymata americana");

        ArachnidCatalogIdentification prepared = receiver.prepare(placed(
                proposing(insect, Map.of("insect", "{\"guilds\":[\"PREDATOR\"],\"beneficial\":true}")),
                misumenaPlacement("1153", "900000002", "900000003")), null);

        assertThat(prepared.newFamily().name()).isEqualTo(ArachnidFamilyName.of("testomisidae"));
        assertThat(prepared.newFamily().huntingStrategy()).isEqualTo(HuntingStrategy.AMBUSH);
        assertThat(prepared.identified()).isEqualTo(ArachnidSpeciesName.of("misumena-vatia"));
    }

    @Test
    void prepare_newFamilyWithoutHuntingStrategy_cutsToOrder() {
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));

        ArachnidCatalogIdentification prepared = receiver.prepare(placed(
                proposing(spiderLineage(), Map.of()), misumenaPlacement("1153", "900000002", "900000003")), null);

        ArachnidOrderName araneae = ArachnidOrderName.of("araneae");
        assertThat(prepared.newFamily()).isNull();
        assertThat(prepared.newGenus()).isNull();
        assertThat(prepared.newSpecies()).isNull();
        assertThat(prepared.identified()).isEqualTo(araneae);
        assertThat(violations("prepare.huntingStrategyNamed", Level.WARN)).as("a spider has one").isEqualTo(1.0);
        assertThat(violations("prepare.huntingStrategyNamed", Level.INFO)).isZero();
    }

    @Test
    void prepare_newHarvestmanFamilyWithoutHuntingStrategy_cutsToOrder_countedAtInfo() {
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));
        EolProposedLineage harvestman = new EolProposedLineage("Animalia", "Arachnida", "Opiliones",
                "Testphalangiidae", "Testphalangium", "Testphalangium testum");
        List<EolTaxon> taxa = new ArrayList<EolTaxon>(arachnidaTaxa());
        taxa.add(taxon(6, "Opiliones", "order", "1179"));
        taxa.add(taxon(7, "Testphalangiidae", "family", "900000005"));
        taxa.add(taxon(8, "Testphalangium", "genus", "900000006"));
        taxa.add(taxon(9, "Testphalangium testum", "species", "900000007"));

        ArachnidCatalogIdentification prepared = receiver.prepare(placed(proposing(harvestman, Map.of()),
                placement(taxa)), null);

        ArachnidOrderName opiliones = ArachnidOrderName.of("opiliones");
        assertThat(prepared.newFamily()).isNull();
        assertThat(prepared.newGenus()).isNull();
        assertThat(prepared.newSpecies()).isNull();
        assertThat(prepared.identified()).isEqualTo(opiliones);
        assertThat(violations("prepare.huntingStrategyNamed", Level.INFO))
                .as("only spiders carry a hunting strategy").isEqualTo(1.0);
        assertThat(violations("prepare.huntingStrategyNamed", Level.WARN)).isZero();
    }

    @Test
    void prepare_noPlacement_usesModelNames() {
        List<String> prompts = new ArrayList<String>();
        ArachnidIdentificationReceiver receiver = receiver(describing(null, prompts));

        ArachnidCatalogIdentification prepared = receiver.prepare(placed(proposing(spiderLineage(), Map.of()), null),
                null);

        assertThat(prepared.newFamily()).as("Thomisidae is in the catalogue: no hunting strategy needed").isNull();
        assertThat(prepared.newGenus().name()).isEqualTo(ArachnidGenusName.of("misumena"));
        assertThat(prepared.newGenus().familyName()).isEqualTo(ArachnidFamilyName.of("thomisidae"));
        assertThat(prepared.newSpecies().name()).isEqualTo(ArachnidSpeciesName.of("misumena-vatia"));
        assertThat(prompts).as("only the genus is a new parent, described without EOL's lineage").singleElement()
                .isEqualTo("Taxon: Misumena");
    }

    @Test
    void prepare_newOrder_placedAtTheDeepestCladeOnItsLineage() {
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));
        ProposedAnswer camelSpider = camelSpider();
        List<EolTaxon> taxa = new ArrayList<EolTaxon>(arachnidaTaxa());
        taxa.add(taxon(7, "Solifugae", "order", "1500"));

        ArachnidCatalogIdentification prepared = receiver.prepare(placed(camelSpider, placement(taxa)), null);

        assertThat(prepared.newOrder().name()).isEqualTo(ArachnidOrderName.of("solifugae"));
        assertThat(prepared.newOrder().placedIn()).isEqualTo(CladeName.of("arachnida"));
        assertThat(prepared.newOrder().description()).isEqualTo(MODEL_DESCRIPTION);
        assertThat(violations("prepare.arachnidaOnLineage", Level.WARN)).as("the tree answered it").isZero();
        assertThat(violations("prepare.lineagePlaced", Level.INFO)).isZero();
    }

    @Test
    void prepare_lineageWithGenusButNoFamily_cutToTheOrder_missingRungCounted() {
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));
        List<EolTaxon> taxa = new ArrayList<EolTaxon>(arachnidaTaxa());
        taxa.add(taxon(6, "Araneae", "order", "1153"));
        taxa.add(taxon(8, "Misumena", "genus", "900000002"));
        taxa.add(taxon(9, "Misumena vatia", "species", "900000003"));

        ArachnidCatalogIdentification prepared = receiver.prepare(placed(proposing(spiderLineage(), Map.of()),
                placement(taxa)), null);

        assertThat(prepared.identified()).as("the model's Thomisidae never fills EOL's gap")
                .isEqualTo(ArachnidOrderName.of("araneae"));
        assertThat(prepared.newGenus()).isNull();
        assertThat(prepared.newSpecies()).isNull();
        assertThat(violations("prepare.rungNamed.family", Level.INFO)).isEqualTo(1.0);
    }

    @Test
    void prepare_placedLineageWithoutAnOrder_refusedAsUnplaceable() {
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));
        List<EolTaxon> taxa = new ArrayList<EolTaxon>(arachnidaTaxa());
        taxa.add(taxon(6, "Acari", "superorder", "1154"));
        taxa.add(taxon(7, "Testmitidae", "family", "900000004"));

        assertThatThrownBy(() -> receiver.prepare(placed(proposing(mite(), Map.of()), placement(taxa)), null))
                .isInstanceOfSatisfying(IdentificationRefused.class, refused ->
                        assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.UNPLACEABLE));
        assertThat(violations("prepare.orderPlaced", Level.ERROR)).isEqualTo(1.0);
    }

    @Test
    void prepare_noPlacement_modelNamedNoOrder_isAFault() {
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));

        assertThatThrownBy(() -> receiver.prepare(placed(proposing(mite(), Map.of()), null), null))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void prepare_modelNamesMissingFamily_cutToTheOrder_countedAtWarn() {
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));
        EolProposedLineage noFamily = new EolProposedLineage("Animalia", "Arachnida", "Araneae", null, "Misumena",
                "Misumena vatia");

        ArachnidCatalogIdentification prepared = receiver.prepare(placed(proposing(noFamily, Map.of()), null), null);

        assertThat(prepared.identified()).isEqualTo(ArachnidOrderName.of("araneae"));
        assertThat(violations("prepare.rungNamed.family", Level.WARN)).isEqualTo(1.0);
    }

    @Test
    void prepare_strategyNotAConstant_counted_thenTakenFromTheDescriptionCall() {
        ArachnidIdentificationReceiver receiver = receiver(describing("AMBUSH", new ArrayList<String>()));

        ArachnidCatalogIdentification prepared = receiver.prepare(placed(
                proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"SIT_AND_WAIT\"}")),
                misumenaPlacement("1153", "900000002", "900000003")), null);

        assertThat(prepared.newFamily().huntingStrategy()).isEqualTo(HuntingStrategy.AMBUSH);
        assertThat(violations("prepare.huntingStrategy", Level.WARN)).isEqualTo(1.0);
    }

    @Test
    void prepare_newOrderWithoutPlacement_arachnidaFloor_countedAtInfo() {
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));

        ArachnidCatalogIdentification prepared = receiver.prepare(placed(camelSpider(), null), null);

        assertThat(prepared.newOrder().placedIn()).isEqualTo(CladeName.of("arachnida"));
        assertThat(violations("prepare.lineagePlaced", Level.INFO)).isEqualTo(1.0);
    }

    @Test
    void prepare_newOrderWhoseCladesStopAboveArachnida_arachnidaFloor_countedAtWarn() {
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));
        List<EolTaxon> taxa = new ArrayList<EolTaxon>(arachnidaTaxa().subList(0, 4));
        taxa.add(taxon(5, "Arachnida", "class", "999999999"));
        taxa.add(taxon(7, "Solifugae", "order", "1500"));

        ArachnidCatalogIdentification prepared = receiver.prepare(placed(camelSpider(), placement(taxa)), null);

        assertThat(prepared.newOrder().placedIn()).as("never Arthropoda").isEqualTo(CladeName.of("arachnida"));
        assertThat(violations("prepare.arachnidaOnLineage", Level.WARN)).isEqualTo(1.0);
    }

    // ----- citations -----

    @Test
    void prepare_stepWithoutPageId_noCitation_counted() {
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));

        receiver.prepare(placed(proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"AMBUSH\"}")),
                misumenaPlacement("1153", null, "900000003")), null);

        CitationAssociationQuery associations = nte.get(CitationAssociationQuery.class);
        assertThat(associations.findByCitationName(CitationName.of("eol-testomisidae-900000001")).size())
                .isEqualTo(1);
        assertThat(associations.findByCitationName(CitationName.of("eol-misumena-vatia-900000003")).size())
                .isEqualTo(1);
        assertThat(violations("writeCitations.noPageId", Level.INFO)).as("the genus step has no page id")
                .isEqualTo(1.0);
    }

    // ----- the rank source -----

    @Test
    void prepare_aNewRankWithAPage_describesFromTheRankSource() {
        List<String> prompts = new ArrayList<String>();
        ArachnidIdentificationReceiver receiver = receiver(describing(null, prompts));

        receiver.prepare(placed(proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"AMBUSH\"}")), solifugidPlacement("166", "900000012")), null);

        assertThat(seededFacts().text()).isNotBlank();
        assertThat(prompts).as("the new order's page is in the Dynamic Hierarchy, so its description is written from EOL's facts")
                .anySatisfy(prompt -> assertThat(prompt).contains(seededFacts().text()));
    }

    @Test
    void prepare_aNewRankWithFacts_citesThemOnThatRank() {
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));

        receiver.prepare(placed(proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"AMBUSH\"}")), solifugidPlacement("166", "900000012")), null);

        assertThat(seededFacts().citations()).isNotEmpty();
        assertThat(seededFacts().citations()).allSatisfy(citation -> assertThat(nte.get(CitationAssociationQuery.class)
                .findByCitationName(citation.name()).size()).as("attributed to the rank whose page it came from")
                .isEqualTo(1));
    }

    @Test
    void prepare_aRungWithNoPageId_keepsTheLineageSummary() {
        List<String> prompts = new ArrayList<String>();
        ArachnidIdentificationReceiver receiver = receiver(describing(null, prompts));

        receiver.prepare(placed(proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"AMBUSH\"}")), solifugidPlacement("166", null)), null);

        assertThat(prompts).filteredOn(prompt -> prompt.startsWith("Taxon: Testsolus"))
                .singleElement().satisfies(prompt -> assertThat(prompt)
                        .contains("Lineage in the Encyclopedia of Life, root first: "));
    }

    @Test
    void prepare_whenTheRankSourceFails_describesFromTheLineageAndNotesTheFailure() {
        List<String> prompts = new ArrayList<String>();
        EolRankSource failing = pages -> {
            throw new IllegalStateException("EOL is down");
        };
        ArachnidIdentificationReceiver receiver = new ArachnidIdentificationReceiver(describing(null, prompts),
                nte.get(LibraryCommand.class), nte.get(ArachnidQuery.class), nte.get(TreeOfLifeQuery.class),
                nte.get(ArachnidCatalogIdentificationTransaction.class), failing);

        receiver.prepare(placed(proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"AMBUSH\"}")), solifugidPlacement("166", "900000012")), null);

        assertThat(prompts).as("every new rung is described from its lineage")
                .isNotEmpty()
                .allSatisfy(prompt -> assertThat(prompt)
                        .contains("Lineage in the Encyclopedia of Life, root first: "));
        assertThat(violations("factsOf.rankSource", Level.ERROR)).as("the failure is noticed once").isEqualTo(1.0);
    }

    @Test
    void prepare_aRungWhoseDescriptionFellBack_citesNoFacts() {
        TextGenerationService failing = (tool, systemPrompt, userPrompt) -> {
            throw new IllegalStateException("model is down");
        };
        ArachnidIdentificationReceiver receiver = receiver(failing);

        receiver.prepare(placed(proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"AMBUSH\"}")), solifugidPlacement("166", "900000012")), null);

        assertThat(seededFacts().citations()).isNotEmpty();
        assertThat(seededFacts().citations()).allSatisfy(citation -> assertThat(nte.get(CitationAssociationQuery.class)
                .findByCitationName(citation.name()).size()).as("a placeholder states none of the facts").isZero());
    }

    // ----- the catalogue write -----

    @Test
    void commit_returnsSpeciesEntityRef() {
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));
        ArachnidCatalogIdentification prepared = receiver.prepare(placed(
                proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"AMBUSH\"}")),
                misumenaPlacement("1153", "900000002", "900000003")), null);

        EntityRef landing = receiver.commit(prepared);

        ArachnidSpeciesName species = ArachnidSpeciesName.of("misumena-vatia");
        assertThat(landing).isEqualTo(new EntityRef(new ArachnidsDomain(), species));
        assertThat(query.families().getByName(ArachnidFamilyName.of("testomisidae"))).isPresent();
        assertThat(query.genera().getByName(ArachnidGenusName.of("misumena"))).isPresent();
        assertThat(query.species().getByName(species)).isPresent();
        assertThat(query.images().forParentName(species).stream().toList()).as("no photo is written").isEmpty();
    }

    @Test
    void prepare_newFamilyGenusSpecies_repeatsNoSelectUnderTheArmedGate() {
        // every rank below the order is new and cited; the armed select gate fails the test on any repeated select
        ArachnidIdentificationReceiver receiver = receiver(describing("WEB_BUILDER", new ArrayList<String>()));

        EntityRef landing = receiver.commit(receiver.prepare(placed(proposing(modelLineage(), Map.of()),
                misumenaPlacement("1153", "900000002", "900000003")), null));

        assertThat(landing.name()).isEqualTo(ArachnidSpeciesName.of("misumena-vatia"));
        assertThat(query.families().getByName(ArachnidFamilyName.of("testomisidae")).orElseThrow().huntingStrategy())
                .isEqualTo(HuntingStrategy.WEB_BUILDER);
    }

    // ----- fixtures -----

    private ArachnidIdentificationReceiver receiver(TextGenerationService textGeneration) {
        nte.context(ArachnidsTestContextInternal.class).fake(TextGenerationService.class, textGeneration);
        return nte.get(ArachnidIdentificationReceiver.class);
    }

    /** EOL's facts for the seeded page the order step points at: what the real rank source answers. */
    private EolRankFacts seededFacts() {
        return nte.get(EolRankSource.class).factsFor(EolPageId.of("166")).orElseThrow();
    }

    /** A description writer's model: names each taxon in its preschool line, with {@code strategy} when given. */
    private static TextGenerationService describing(@Nullable String strategy, List<String> userPrompts) {
        return (tool, systemPrompt, userPrompt) -> {
            assertThat(systemPrompt).contains("expert arachnologist");
            assertThat(tool.parametersJson()).contains("huntingStrategy");
            userPrompts.add(userPrompt);
            String taxon = userPrompt.lines().findFirst().orElseThrow().substring("Taxon: ".length());
            return new ToolResult("describe_taxon", """
                    {"descriptionPreschool": "A written %s.", "descriptionElementary": "e",
                     "descriptionSecondary": "s", "descriptionUniversity": "u", "features": []%s}
                    """.formatted(taxon, strategy == null ? "" : ", \"huntingStrategy\": \"" + strategy + "\""));
        };
    }

    private double violations(String methodAndName, Level level) {
        return meters.find(MeterNames.CHECK)
                .tag(MeterNames.NAME, "ArachnidIdentificationReceiver." + methodAndName)
                .tag(MeterNames.OUTCOME, MeterNames.VIOLATED)
                .tag(MeterNames.LEVEL, level.tagValue())
                .counters().stream()
                .mapToDouble(Counter::count)
                .sum();
    }

    /** The model's names for the crab spider: a catalogued family, the wrong genus. */
    private static EolProposedLineage modelLineage() {
        return new EolProposedLineage("Animalia", "Arachnida", "Araneae", "Thomisidae", "Misumenops",
                "Misumenops vatius");
    }

    /** A camel spider identified to its order, which the catalogue does not hold. */
    private static ProposedAnswer camelSpider() {
        return new ProposedAnswer(new EolProposedLineage("Animalia", "Arachnida", "Solifugae", null, null, null),
                "ORDER", "Camel Spider", MODEL_DESCRIPTION, List.of(), 0.8, "Huge chelicerae", List.of(), null, null,
                null, Map.of());
    }

    /** A mite the model names to family with no order, as EOL keeps mites under Acari, above any order. */
    private static EolProposedLineage mite() {
        return new EolProposedLineage("Animalia", "Arachnida", null, "Testmitidae", "Testmites", "Testmites minimus");
    }

    /** The model's names, right this time: Thomisidae is in the catalogue. */
    private static EolProposedLineage spiderLineage() {
        return new EolProposedLineage("Animalia", "Arachnida", "Araneae", "Thomisidae", "Misumena", "Misumena vatia");
    }

    private static ProposedAnswer proposing(EolProposedLineage lineage, Map<String, String> extras) {
        return new ProposedAnswer(lineage, "SPECIES", "Goldenrod Crab Spider", MODEL_DESCRIPTION, List.of(), 0.9,
                "White body, red side stripes, crab-like front legs", List.of(), "On a white daisy", null, null,
                extras);
    }

    private static PlacedAnswer placed(ProposedAnswer proposed, @Nullable EolPlacement placement) {
        return new PlacedAnswer(proposed, placement, NaturalistName.of("pat"), "the white spider", null, null, null,
                Instant.parse("2026-12-15T10:00:00Z"));
    }

    /** EOL's lineage down to Arachnida, its page id the one the arachnida clade bookmarks. */
    private static List<EolTaxon> arachnidaTaxa() {
        return List.of(
                taxon(1, "Life", null, null),
                taxon(2, "Eukaryota", null, "2908256"),
                taxon(3, "Animalia", "kingdom", "1"),
                taxon(4, "Arthropoda", "phylum", "164"),
                taxon(5, "Arachnida", "class", "165"));
    }

    /** The crab spider placed by EOL under the test-only family Testomisidae (page 900000001). */
    private static EolPlacement misumenaPlacement(String orderPage, @Nullable String genusPage,
                                                  @Nullable String speciesPage) {
        List<EolTaxon> taxa = new ArrayList<EolTaxon>(arachnidaTaxa());
        taxa.add(taxon(6, "Araneae", "order", orderPage));
        taxa.add(taxon(7, "Testomisidae", "family", "900000001"));
        taxa.add(taxon(8, "Misumena", "genus", genusPage));
        taxa.add(taxon(9, "Misumena vatia", "species", speciesPage));
        return placement(taxa);
    }

    /** A new order of solifuges, on the given page, with a new family, genus and species under it. */
    private static EolPlacement solifugidPlacement(String orderPage, @Nullable String genusPage) {
        List<EolTaxon> taxa = new ArrayList<EolTaxon>(arachnidaTaxa());
        taxa.add(taxon(6, "Solifugae", "order", orderPage));
        taxa.add(taxon(7, "Testsolidae", "family", "900000011"));
        taxa.add(taxon(8, "Testsolus", "genus", genusPage));
        taxa.add(taxon(9, "Testsolus minimus", "species", "900000013"));
        return placement(taxa);
    }

    private static EolPlacement placement(List<EolTaxon> taxa) {
        return new EolPlacement(taxa.getLast(), EolLineage.of(taxa), List.of(), EolReleaseName.of("dh-3-2"));
    }

    private static EolTaxon taxon(int id, String canonicalName, @Nullable String rank, @Nullable String pageId) {
        return new EolTaxon(EolTaxonName.fromTaxonId("EOL-%012d".formatted(id)), null, canonicalName, canonicalName,
                null, rank == null ? null : EolRank.of(rank), pageId == null ? null : EolPageId.of(pageId), null,
                PROVENANCE);
    }
}
