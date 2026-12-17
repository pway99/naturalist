package com.naturalist.arachnids;

import com.naturalist.library.CitationQuery;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.Eol;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.EolRankEntityCollections.RankFactsCollection;
import com.naturalist.authority.eol.EolRankFacts;
import com.naturalist.authority.eol.EolRankSource;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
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
import com.naturalist.events.DomainEvents;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.identification.PagePlacement;
import com.naturalist.identification.PlacedAnswer;
import com.naturalist.identification.RankDescriptionWriter;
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
        assertThat(prepared.newFamily().description()).as("saved as the placeholder, described in the background")
                .isEqualTo(RankDescriptionWriter.FALLBACK_DESCRIPTION);
        assertThat(prepared.newGenus().name()).isEqualTo(ArachnidGenusName.of("misumena"));
        assertThat(prepared.newGenus().familyName()).isEqualTo(ArachnidFamilyName.of("testomisidae"));
        assertThat(prepared.newSpecies().name()).isEqualTo(species);
        assertThat(prepared.newSpecies().genusName()).isEqualTo(ArachnidGenusName.of("misumena"));
        assertThat(prepared.newSpecies().description()).as("the identified rank is the model's")
                .isEqualTo(MODEL_DESCRIPTION);
        assertThat(prepared.newSpecies().commonNames()).containsExactly(CommonName.of("Goldenrod Crab Spider"));
        assertThat(prepared.identified()).isEqualTo(species);
        assertThat(prepared.toDescribe()).as("the new parents, never the identified species")
                .containsExactlyInAnyOrder(ArachnidFamilyName.of("testomisidae"), ArachnidGenusName.of("misumena"));
        assertThat(prompts).as("no text call runs in prepare when the model named the hunting strategy").isEmpty();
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
        assertThat(prepared.newFamily().description().preschool()).as("the call's own description is kept")
                .isEqualTo("A written Testomisidae.");
        assertThat(prepared.toDescribe()).as("the family holds real text: only the genus is queued")
                .containsExactly(ArachnidGenusName.of("misumena"));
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
        assertThat(prepared.toDescribe()).as("only the genus is a new parent")
                .containsExactly(ArachnidGenusName.of("misumena"));
        assertThat(prompts).isEmpty();
        assertThat(prepared.newGenus().eolPage()).as("the model's own names carry no page").isNull();
        assertThat(prepared.newSpecies().eolPage()).isNull();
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
    void pageCitation_isTheCitationTheIdentificationPathWrites() {
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));
        EolPlacement misumena = misumenaPlacement("1153", null, "900000003");
        receiver.prepare(placed(proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"AMBUSH\"}")),
                misumena), null);

        OnlineSource cited = receiver.pageCitation(
                new EntityRef(new ArachnidsDomain(), ArachnidSpeciesName.of("misumena-vatia")), misumena);

        assertThat(cited.name()).isEqualTo(CitationName.of("eol-misumena-vatia-900000003"));
        assertThat(nte.get(CitationQuery.class).getByName(cited.name()))
                .as("the identification path wrote the same citation").contains(cited);
    }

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
    void prepare_whenTheRankSourceFails_describesTheFamilyFromItsLineageAndNotesTheFailure() {
        List<String> prompts = new ArrayList<String>();
        EolRankSource failing = pages -> {
            throw new IllegalStateException("EOL is down");
        };
        ArachnidIdentificationReceiver receiver = new ArachnidIdentificationReceiver(describing("AMBUSH", prompts),
                nte.get(LibraryCommand.class), nte.get(ArachnidQuery.class), nte.get(TreeOfLifeQuery.class),
                nte.get(ArachnidCatalogIdentificationTransaction.class), failing, nte.get(DomainEvents.class),
                nte.get(ArachnidRankDescriber.class));

        receiver.prepare(placed(proposing(modelLineage(), Map.of()),
                misumenaPlacement("1153", "900000002", "900000003")), null);

        assertThat(prompts).as("the family's own call is described from its lineage")
                .singleElement().satisfies(prompt -> assertThat(prompt)
                .contains("Lineage in the Encyclopedia of Life, root first: "));
        assertThat(violations("factsOf.factsLookup", Level.ERROR)).as("the failure is noticed once").isEqualTo(1.0);
    }

    @Test
    void prepare_withTheStrategyNamed_readsNoFacts() {
        List<String> reads = new ArrayList<String>();
        EolRankSource counting = pages -> {
            reads.add("read");
            return RankFactsCollection.empty();
        };
        ArachnidIdentificationReceiver receiver = new ArachnidIdentificationReceiver(
                describing(null, new ArrayList<String>()), nte.get(LibraryCommand.class),
                nte.get(ArachnidQuery.class), nte.get(TreeOfLifeQuery.class),
                nte.get(ArachnidCatalogIdentificationTransaction.class), counting, nte.get(DomainEvents.class),
                nte.get(ArachnidRankDescriber.class));

        receiver.prepare(placed(proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"AMBUSH\"}")),
                misumenaPlacement("1153", "900000002", "900000003")), null);

        assertThat(reads).as("no required-field call, so no EOL facts").isEmpty();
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
        assertThat(query.families().getByName(ArachnidFamilyName.of("testomisidae")).orElseThrow().eolPage())
                .as("each new parent holds its lineage step's page").isEqualTo(EolPageId.of("900000001"));
        assertThat(query.genera().getByName(ArachnidGenusName.of("misumena")).orElseThrow().eolPage())
                .isEqualTo(EolPageId.of("900000002"));
        assertThat(query.species().getByName(species).orElseThrow().eolPage()).as("and so does the identified rank")
                .isEqualTo(EolPageId.of("900000003"));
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

    // ----- the background description -----

    @Test
    void newParents_areSavedAsPlaceholders_andPublishedOnce() {
        List<ArachnidRanksToDescribe> published = new ArrayList<ArachnidRanksToDescribe>();
        nte.get(DomainEvents.class).subscribe(ArachnidRanksToDescribe.class, published::add);
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));

        receiver.commit(receiver.prepare(placed(
                proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"AMBUSH\"}")),
                misumenaPlacement("1153", "900000002", "900000003")), null));

        assertThat(published).singleElement().satisfies(event -> assertThat(event.ranks())
                .containsExactlyInAnyOrder(ArachnidFamilyName.of("testomisidae"), ArachnidGenusName.of("misumena")));
        assertThat(query.families().getByName(ArachnidFamilyName.of("testomisidae")).orElseThrow().description())
                .isEqualTo(RankDescriptionWriter.FALLBACK_DESCRIPTION);
        assertThat(query.genera().getByName(ArachnidGenusName.of("misumena")).orElseThrow().description())
                .isEqualTo(RankDescriptionWriter.FALLBACK_DESCRIPTION);
        assertThat(query.species().getByName(ArachnidSpeciesName.of("misumena-vatia")).orElseThrow().description())
                .as("the identified rank keeps the model's own").isEqualTo(MODEL_DESCRIPTION);
    }

    @Test
    void cataloguedParents_publishNothing() {
        List<ArachnidRanksToDescribe> published = new ArrayList<ArachnidRanksToDescribe>();
        nte.get(DomainEvents.class).subscribe(ArachnidRanksToDescribe.class, published::add);
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));
        EolProposedLineage known = new EolProposedLineage("Animalia", "Arachnida", "Araneae", "Thomisidae",
                "Misumessus", "Misumessus testensis");

        receiver.commit(receiver.prepare(placed(proposing(known, Map.of()), null), null));

        assertThat(published).isEmpty();
    }

    @Test
    void cataloguedPlaceholderParent_isQueued() {
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));
        ArachnidFamily thomisidae = query.families().getByName(ArachnidFamilyName.of("thomisidae")).orElseThrow();
        nte.get(ArachnidCommand.class).families()
                .update(thomisidae.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));
        List<ArachnidRanksToDescribe> published = new ArrayList<ArachnidRanksToDescribe>();
        nte.get(DomainEvents.class).subscribe(ArachnidRanksToDescribe.class, published::add);
        EolProposedLineage known = new EolProposedLineage("Animalia", "Arachnida", "Araneae", "Thomisidae",
                "Misumessus", "Misumessus testensis");

        receiver.commit(receiver.prepare(placed(proposing(known, Map.of()), null), null));

        assertThat(published).singleElement().satisfies(event -> assertThat(event.ranks())
                .containsExactly(ArachnidFamilyName.of("thomisidae")));
    }

    @Test
    void aFamilyWithoutStrategy_isDescribedInline_andNotQueued() {
        List<ArachnidRanksToDescribe> published = new ArrayList<ArachnidRanksToDescribe>();
        nte.get(DomainEvents.class).subscribe(ArachnidRanksToDescribe.class, published::add);
        List<String> prompts = new ArrayList<String>();
        ArachnidIdentificationReceiver receiver = receiver(describing("AMBUSH", prompts));

        receiver.commit(receiver.prepare(placed(proposing(modelLineage(), Map.of()),
                misumenaPlacement("1153", "900000002", "900000003")), null));

        assertThat(prompts).singleElement().satisfies(prompt -> assertThat(prompt).startsWith("Taxon: Testomisidae"));
        assertThat(published).singleElement().satisfies(event -> assertThat(event.ranks())
                .containsExactly(ArachnidGenusName.of("misumena")));
        assertThat(query.families().getByName(ArachnidFamilyName.of("testomisidae")).orElseThrow().description()
                .preschool()).isEqualTo("A written Testomisidae.");
    }

    @Test
    void aFamilyWithTheModelsStrategy_isQueued() {
        List<ArachnidRanksToDescribe> published = new ArrayList<ArachnidRanksToDescribe>();
        nte.get(DomainEvents.class).subscribe(ArachnidRanksToDescribe.class, published::add);
        List<String> prompts = new ArrayList<String>();
        ArachnidIdentificationReceiver receiver = receiver(describing(null, prompts));

        receiver.commit(receiver.prepare(placed(
                proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"AMBUSH\"}")),
                misumenaPlacement("1153", "900000002", "900000003")), null));

        assertThat(prompts).isEmpty();
        assertThat(published).singleElement().satisfies(event -> assertThat(event.ranks())
                .contains(ArachnidFamilyName.of("testomisidae")));
    }

    @Test
    void aNewOrderWithANewFamilyAndNoStrategy_isCutToTheOrder_savedAsPlaceholder_andQueued() {
        List<ArachnidRanksToDescribe> published = new ArrayList<ArachnidRanksToDescribe>();
        nte.get(DomainEvents.class).subscribe(ArachnidRanksToDescribe.class, published::add);
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));
        List<EolTaxon> taxa = new ArrayList<EolTaxon>(arachnidaTaxa());
        taxa.add(taxon(6, "Testopiliones", "order", "1179"));
        taxa.add(taxon(7, "Testphalangiidae", "family", "900000005"));
        taxa.add(taxon(8, "Testphalangium", "genus", "900000006"));
        taxa.add(taxon(9, "Testphalangium testum", "species", "900000007"));
        EolProposedLineage model = new EolProposedLineage("Animalia", "Arachnida", "Testopiliones",
                "Testphalangiidae", "Testphalangium", "Testphalangium testum");

        EntityRef landing = receiver.commit(receiver.prepare(placed(proposing(model, Map.of()), placement(taxa)),
                null));

        ArachnidOrderName order = ArachnidOrderName.of("testopiliones");
        assertThat(landing.name()).isEqualTo(order);
        assertThat(query.families().getByName(ArachnidFamilyName.of("testphalangiidae"))).isEmpty();
        assertThat(query.orders().getByName(order).orElseThrow().description())
                .isEqualTo(RankDescriptionWriter.FALLBACK_DESCRIPTION);
        assertThat(published).singleElement().satisfies(event -> assertThat(event.ranks()).containsExactly(order));
    }

    @Test
    void identifiedCataloguedPlaceholderRank_isQueued() {
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));
        ArachnidFamily stored = query.families().getByName(ArachnidFamilyName.of("thomisidae")).orElseThrow();
        nte.get(ArachnidCommand.class).families().update(stored.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));
        List<ArachnidRanksToDescribe> published = new ArrayList<ArachnidRanksToDescribe>();
        nte.get(DomainEvents.class).subscribe(ArachnidRanksToDescribe.class, published::add);
        ProposedAnswer proposed = proposing(new EolProposedLineage("Animalia", "Arachnida", "Araneae", "Thomisidae", null, null), Map.of());
        ProposedAnswer family = new ProposedAnswer(proposed.lineage(), "FAMILY", proposed.commonName(),
                proposed.description(), proposed.features(), proposed.confidence(), proposed.evidence(),
                proposed.alternatives(), proposed.sightingNotes(), proposed.referenceUrl(), null, proposed.extrasJson());

        receiver.commit(receiver.prepare(placed(family, null), null));

        assertThat(published).singleElement().satisfies(event -> assertThat(event.ranks())
                .containsExactly(ArachnidFamilyName.of("thomisidae")));
    }

    // ----- an EOL page a naturalist named -----

    @Test
    void catalogued_returnsHeldRank() {
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));

        assertThat(receiver.catalogued(pagePlacement("7955")))
                .contains(new EntityRef(new ArachnidsDomain(), ArachnidFamilyName.of("thomisidae")));
        assertThat(receiver.catalogued(pagePlacement("1253632"))).as("Misumena vatia is not catalogued").isEmpty();
    }

    // ----- a name built from EOL's canonical name is observed before it is read (J4) -----

    /** The crab spider with its species spelled with an accented letter, which slugs to no catalogue name. */
    private static EolPlacement accentedMisumena() {
        List<EolTaxon> taxa = new ArrayList<EolTaxon>(arachnidaTaxa());
        taxa.add(taxon(6, "Araneae", "order", "1178"));
        taxa.add(taxon(7, "Thomisidae", "family", "7955"));
        taxa.add(taxon(8, "Misumena", "genus", null));
        taxa.add(taxon(9, "Misumena v\u00e1tia", "species", "1253632"));
        return placement(taxa);
    }

    @Test
    void catalogued_aNameTheCatalogueCannotSlug_isRefusedUnderTheReceiver() {
        ArachnidIdentificationReceiver receiver = receiver(describing(null, new ArrayList<String>()));

        assertThatThrownBy(() -> receiver.catalogued(accentedMisumena()))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageName");

        assertThat(violations("catalogued.pageName", Level.ERROR)).isEqualTo(1.0);
    }

    @Test
    void prepare_aPlacedNameTheCatalogueCannotSlug_isRefusedBeforeAnyRead() {
        List<String> prompts = new ArrayList<String>();
        ArachnidIdentificationReceiver receiver = receiver(describing("AMBUSH", prompts));

        assertThatThrownBy(() -> receiver.prepare(placed(proposing(spiderLineage(), Map.of()), accentedMisumena()),
                null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageName");

        assertThat(violations("prepare.pageName", Level.ERROR)).isEqualTo(1.0);
        assertThat(prompts).isEmpty();
    }

    @Test
    void pagePrepare_aNameTheCatalogueCannotSlug_isRefusedBeforeTheModelCall() {
        List<String> prompts = new ArrayList<String>();
        ArachnidIdentificationReceiver receiver = receiver(describing("AMBUSH", prompts));
        List<String> charges = new ArrayList<String>();

        assertThatThrownBy(() -> receiver.prepare(new PagePlacement(accentedMisumena(), NaturalistName.of("pat")),
                () -> charges.add("charge")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageName");

        assertThat(charges).as("nothing charged").isEmpty();
        assertThat(prompts).isEmpty();
        assertThat(violations("prepare.pageName", Level.ERROR)).isEqualTo(1.0);
    }

    @Test
    void pageSpecies_describedInline() {
        List<String> prompts = new ArrayList<String>();
        OnlineSource fact = Eol.citation(CitationName.of("eol-fact-misumena-vatia-test"), EolPageId.of("1253632"),
                "Misumena vatia -- a TraitBank fact", null, null, null);
        // the test hierarchy holds no TraitBank fact for the species' page: a source that has one
        EolRankSource withFacts = pages -> RankFactsCollection.of(pages.contains(EolPageId.of("1253632"))
                ? List.of(new EolRankFacts(EolPageId.of("1253632"), "Lives on flowers.", List.of(fact)))
                : List.of());
        TextGenerationService writing = pageWriting(null, prompts);
        ArachnidRankDescriber describer = new ArachnidRankDescriber(nte.get(EolHierarchyQuery.class), withFacts,
                writing, nte.get(LibraryCommand.class));
        ArachnidIdentificationReceiver receiver = new ArachnidIdentificationReceiver(writing,
                nte.get(LibraryCommand.class), nte.get(ArachnidQuery.class), nte.get(TreeOfLifeQuery.class),
                nte.get(ArachnidCatalogIdentificationTransaction.class), withFacts, nte.get(DomainEvents.class),
                describer);
        List<ArachnidRanksToDescribe> published = new ArrayList<ArachnidRanksToDescribe>();
        nte.get(DomainEvents.class).subscribe(ArachnidRanksToDescribe.class, published::add);

        ArachnidCatalogIdentification prepared = receiver.prepare(page("1253632"), NO_CHARGE);

        ArachnidSpeciesName species = ArachnidSpeciesName.of("misumena-vatia");
        ArachnidGenusName genus = ArachnidGenusName.of("misumena");
        assertThat(prepared.newOrder()).as("Araneae is catalogued").isNull();
        assertThat(prepared.newFamily()).as("Thomisidae is catalogued: the catalogue wins").isNull();
        assertThat(prepared.newGenus().name()).isEqualTo(genus);
        assertThat(prepared.newGenus().familyName()).isEqualTo(ArachnidFamilyName.of("thomisidae"));
        assertThat(prepared.newGenus().description()).isEqualTo(RankDescriptionWriter.FALLBACK_DESCRIPTION);
        assertThat(prepared.newSpecies().name()).isEqualTo(species);
        assertThat(prepared.newSpecies().description().preschool()).isEqualTo("A written Misumena vatia.");
        assertThat(prepared.newSpecies().commonNames()).isEmpty();
        assertThat(prepared.newSpecies().sightingNotes()).isNull();
        assertThat(prepared.identified()).isEqualTo(species);
        assertThat(prepared.toDescribe()).as("the new genus, never the identified species").containsExactly(genus);
        assertThat(prompts).as("one text call: the species").singleElement()
                .satisfies(prompt -> assertThat(prompt).startsWith("Taxon: Misumena vatia"));
        assertThat(prepared.factCitations()).containsOnlyKeys(species);
        assertThat(prepared.factCitations().get(species)).containsExactly(fact);
        CitationAssociationQuery associations = nte.get(CitationAssociationQuery.class);
        assertThat(associations.findByCitationName(fact.name()).size()).as("nothing is cited before the write")
                .isZero();

        EntityRef landing = receiver.commit(prepared);

        assertThat(landing).isEqualTo(new EntityRef(new ArachnidsDomain(), species));
        assertThat(query.species().getByName(species).orElseThrow().description().preschool())
                .isEqualTo("A written Misumena vatia.");
        assertThat(query.species().getByName(species).orElseThrow().eolPage()).as("the page the naturalist named")
                .isEqualTo(EolPageId.of("1253632"));
        assertThat(query.genera().getByName(genus).orElseThrow().eolPage()).as("the new genus, its step's page")
                .isEqualTo(prepared.newGenus().eolPage()).isNotNull();
        assertThat(associations.findByCitationName(fact.name()).size()).as("the fact, cited after the write")
                .isEqualTo(1);
        assertThat(associations.findByCitationName(CitationName.of("eol-misumena-vatia-1253632")).size())
                .as("no vision citation on the page path").isZero();
        assertThat(published).singleElement().satisfies(event -> assertThat(event.ranks()).containsExactly(genus));
    }

    @Test
    void pageFamily_withStrategy_describedInline_notQueued() {
        List<String> prompts = new ArrayList<String>();
        ArachnidIdentificationReceiver receiver = receiver(pageWriting("WEB_BUILDER", prompts));

        ArachnidCatalogIdentification prepared = receiver.prepare(page("8785"), NO_CHARGE);

        ArachnidFamilyName hypochilidae = ArachnidFamilyName.of("hypochilidae");
        assertThat(prepared.newFamily().name()).isEqualTo(hypochilidae);
        assertThat(prepared.newFamily().orderName()).isEqualTo(ArachnidOrderName.of("araneae"));
        assertThat(prepared.newFamily().huntingStrategy()).as("from its describe call")
                .isEqualTo(HuntingStrategy.WEB_BUILDER);
        assertThat(prepared.newFamily().description().preschool()).isEqualTo("A written Hypochilidae.");
        assertThat(prepared.newFamily().commonNames()).isEmpty();
        assertThat(prepared.identified()).isEqualTo(hypochilidae);
        assertThat(prepared.toDescribe()).isEmpty();
        assertThat(prompts).singleElement().satisfies(prompt -> assertThat(prompt).startsWith("Taxon: Hypochilidae"));
    }

    @Test
    void pageFamily_withoutStrategy_refused() {
        List<String> prompts = new ArrayList<String>();
        ArachnidIdentificationReceiver receiver = receiver(pageWriting(null, prompts));

        assertThatThrownBy(() -> receiver.prepare(page("8785"), NO_CHARGE))
                .as("never cut to the order").isInstanceOf(InvariantViolationException.class);
        assertThat(violations("prepare.huntingStrategyNamed", Level.ERROR)).isEqualTo(1.0);
        assertThat(prompts).hasSize(1);
    }

    @Test
    void pageSpecies_lineageWithoutItsGenus_refused() {
        ArachnidIdentificationReceiver receiver = receiver(pageWriting(null, new ArrayList<String>()));
        List<EolTaxon> taxa = new ArrayList<EolTaxon>(arachnidaTaxa());
        taxa.add(taxon(6, "Araneae", "order", "166"));
        taxa.add(taxon(7, "Thomisidae", "family", "7955"));
        taxa.add(taxon(9, "Misumena vatia", "species", "1253632"));

        assertThatThrownBy(() -> receiver.prepare(new PagePlacement(placement(taxa), NaturalistName.of("pat")), NO_CHARGE))
                .isInstanceOf(InvariantViolationException.class);
        assertThat(violations("prepare.pageRankReached", Level.ERROR)).isEqualTo(1.0);
    }

    // ----- the caller's budget: run once, immediately before the one description call -----

    @Test
    void pagePrepare_runsBeforeModelCallOnce_beforeTheDescriptionCall() {
        List<String> calls = new ArrayList<String>();
        TextGenerationService writer = pageWriting("WEB_BUILDER", new ArrayList<String>());
        ArachnidIdentificationReceiver receiver = receiver((tool, system, user) -> {
            calls.add("model");
            return writer.generate(tool, system, user);
        });

        receiver.prepare(page("8785"), () -> calls.add("charge"));

        assertThat(calls).containsExactly("charge", "model");
    }

    @Test
    void pageRefusedOnItsData_neverRunsBeforeModelCall() {
        List<String> prompts = new ArrayList<String>();
        ArachnidIdentificationReceiver receiver = receiver(pageWriting(null, prompts));
        List<String> charges = new ArrayList<String>();
        List<EolTaxon> taxa = new ArrayList<EolTaxon>(arachnidaTaxa());
        taxa.add(taxon(6, "Araneae", "order", "166"));
        taxa.add(taxon(7, "Thomisidae", "family", "7955"));
        taxa.add(taxon(9, "Misumena vatia", "species", "1253632"));

        assertThatThrownBy(() -> receiver.prepare(new PagePlacement(placement(taxa), NaturalistName.of("pat")),
                () -> charges.add("charge")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageRankReached");

        assertThat(charges).as("nothing charged").isEmpty();
        assertThat(prompts).isEmpty();
    }

    @Test
    void budgetRefusal_makesNoTextGenerationCall() {
        List<String> prompts = new ArrayList<String>();
        ArachnidIdentificationReceiver receiver = receiver(pageWriting("WEB_BUILDER", prompts));
        IllegalStateException overBudget = new IllegalStateException("over budget");

        assertThatThrownBy(() -> receiver.prepare(page("8785"), () -> {
            throw overBudget;
        })).isSameAs(overBudget);

        assertThat(prompts).isEmpty();
    }

    // ----- one name for the identified rank: catalogued finds what prepare created -----

    @Test
    void catalogued_findsTheSpeciesAPageCreated_evenWhenItsCanonicalNameCarriesASubgenus() {
        ArachnidIdentificationReceiver receiver = receiver(pageWriting(null, new ArrayList<String>()));
        EolPlacement real = pagePlacement("1253632");
        EolTaxon taxon = real.placed();
        // EOL spells some species with their subgenus; the catalogue names a species by genus and epithet
        EolPlacement subgenus = new EolPlacement(new EolTaxon(taxon.name(), taxon.parent(), taxon.scientificName(),
                "Misumena (Misumena) vatia", taxon.authorship(), taxon.rank(), taxon.pageId(), taxon.landmark(),
                taxon.provenance()), real.lineage(), real.findings(), real.release());

        EntityRef landed = receiver.commit(receiver.prepare(new PagePlacement(subgenus, NaturalistName.of("pat")),
                NO_CHARGE));

        assertThat(landed).isEqualTo(new EntityRef(new ArachnidsDomain(), ArachnidSpeciesName.of("misumena-vatia")));
        assertThat(receiver.catalogued(subgenus)).contains(landed);
    }

    // ----- fixtures -----

    /** EOL's own placement of a page, from the test hierarchy. */
    private EolPlacement pagePlacement(String pageId) {
        EolHierarchyQuery hierarchy = nte.get(EolHierarchyQuery.class);
        EolPageId page = EolPageId.of(pageId);
        return new EolPlacement(hierarchy.taxa().byPageId(page).orElseThrow(),
                hierarchy.taxa().lineage(page).orElseThrow(), List.of(),
                hierarchy.releases().current().orElseThrow().name());
    }

    /** The caller's reservation, where a test does not watch it. */
    private static final Runnable NO_CHARGE = () -> {
    };

    private PagePlacement page(String pageId) {
        return new PagePlacement(pagePlacement(pageId), NaturalistName.of("pat"));
    }

    /** A description writer's model for a page: names each taxon, with {@code strategy} when given. */
    private static TextGenerationService pageWriting(@Nullable String strategy, List<String> userPrompts) {
        return (tool, systemPrompt, userPrompt) -> {
            userPrompts.add(userPrompt);
            String taxon = userPrompt.lines().findFirst().orElseThrow().substring("Taxon: ".length());
            return new ToolResult("describe_taxon", """
                    {"descriptionPreschool": "A written %s.", "descriptionElementary": "e",
                     "descriptionSecondary": "s", "descriptionUniversity": "u", "features": []%s}
                    """.formatted(taxon, strategy == null ? "" : ", \"huntingStrategy\": \"" + strategy + "\""));
        };
    }

    private ArachnidIdentificationReceiver receiver(TextGenerationService textGeneration) {
        nte.context(ArachnidsTestContextInternal.class).fake(TextGenerationService.class, textGeneration);
        return nte.get(ArachnidIdentificationReceiver.class);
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

    private static EolPlacement placement(List<EolTaxon> taxa) {
        return new EolPlacement(taxa.getLast(), EolLineage.of(taxa), List.of(), EolReleaseName.of("dh-3-2"));
    }

    private static EolTaxon taxon(int id, String canonicalName, @Nullable String rank, @Nullable String pageId) {
        return new EolTaxon(EolTaxonName.fromTaxonId("EOL-%012d".formatted(id)), null, canonicalName, canonicalName,
                null, rank == null ? null : EolRank.of(rank), pageId == null ? null : EolPageId.of(pageId), null,
                PROVENANCE);
    }
}
