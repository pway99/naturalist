package com.naturalist.arachnids;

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
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.Catalogued;
import com.naturalist.identification.IdentificationRefused;
import com.naturalist.identification.PagePlacement;
import com.naturalist.identification.PlacedAnswer;
import com.naturalist.identification.ProposedAnswer;
import com.naturalist.identification.RankCitation;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.identification.ReceiverExtras;
import com.naturalist.library.CitationAssociationQuery;
import com.naturalist.library.LibraryCommand;
import com.naturalist.library.TreeOfLifeQuery;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MeterNames;
import com.naturalist.test.context.Wired;
import com.naturalist.textgeneration.TextGenerationServiceMock;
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
        ArachnidIdentificationReceiver receiver = receiver(null);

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
        ArachnidIdentificationReceiver receiver = receiver(null);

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
                .isEqualTo(Description.PLACEHOLDER);
        assertThat(prepared.newGenus().name()).isEqualTo(ArachnidGenusName.of("misumena"));
        assertThat(prepared.newGenus().familyName()).isEqualTo(ArachnidFamilyName.of("testomisidae"));
        assertThat(prepared.newSpecies().name()).isEqualTo(species);
        assertThat(prepared.newSpecies().genusName()).isEqualTo(ArachnidGenusName.of("misumena"));
        assertThat(prepared.newSpecies().description()).as("no text of the reply is saved")
                .isEqualTo(Description.PLACEHOLDER);
        assertThat(prepared.newSpecies().commonNames()).isEmpty();
        assertThat(prepared.newSpecies().sightingNotes()).isNull();
        assertThat(prepared.identified()).isEqualTo(species);
        assertThat(prepared.toDescribe()).as("every new rank, the identified species included")
                .containsExactlyInAnyOrder(ArachnidFamilyName.of("testomisidae"), ArachnidGenusName.of("misumena"),
                        species);
        assertThat(model().userPrompts()).as("no text call runs in prepare when the model named the hunting strategy").isEmpty();
    }

    @Test
    void prepare_modelCalledItInsect_extrasEmpty_huntingStrategyFromDescriptionCall() {
        ArachnidIdentificationReceiver receiver = receiver("AMBUSH");
        EolProposedLineage insect = new EolProposedLineage("Animalia", "Insecta", "Hemiptera", "Reduviidae",
                "Phymata", "Phymata americana");

        ArachnidCatalogIdentification prepared = receiver.prepare(placed(
                proposing(insect, Map.of("insect", "{\"guilds\":[\"PREDATOR\"],\"beneficial\":true}")),
                misumenaPlacement("1153", "900000002", "900000003")), null);

        assertThat(prepared.newFamily().name()).isEqualTo(ArachnidFamilyName.of("testomisidae"));
        assertThat(prepared.newFamily().huntingStrategy()).isEqualTo(HuntingStrategy.AMBUSH);
        assertThat(prepared.identified()).isEqualTo(ArachnidSpeciesName.of("misumena-vatia"));
        assertThat(prepared.newFamily().description().preschool()).as("the call's own description is kept")
                .isEqualTo(TextGenerationServiceMock.written("Testomisidae", "descriptionPreschool"));
        assertThat(prepared.toDescribe()).as("the family holds real text: only the ranks below it are queued")
                .containsExactlyInAnyOrder(ArachnidGenusName.of("misumena"), ArachnidSpeciesName.of("misumena-vatia"));
    }

    @Test
    void prepare_newFamilyWithoutHuntingStrategy_cutsToOrder() {
        ArachnidIdentificationReceiver receiver = receiver(null);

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
        ArachnidIdentificationReceiver receiver = receiver(null);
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
        ArachnidIdentificationReceiver receiver = receiver(null);

        ArachnidCatalogIdentification prepared = receiver.prepare(placed(proposing(spiderLineage(), Map.of()), null),
                null);

        assertThat(prepared.newFamily()).as("Thomisidae is in the catalogue: no hunting strategy needed").isNull();
        assertThat(prepared.newGenus().name()).isEqualTo(ArachnidGenusName.of("misumena"));
        assertThat(prepared.newGenus().familyName()).isEqualTo(ArachnidFamilyName.of("thomisidae"));
        assertThat(prepared.newSpecies().name()).isEqualTo(ArachnidSpeciesName.of("misumena-vatia"));
        assertThat(prepared.toDescribe()).as("the new genus and species")
                .containsExactlyInAnyOrder(ArachnidGenusName.of("misumena"), ArachnidSpeciesName.of("misumena-vatia"));
        assertThat(model().userPrompts()).isEmpty();
        assertThat(prepared.newGenus().eolPage()).as("the model's own names carry no page").isNull();
        assertThat(prepared.newSpecies().eolPage()).isNull();
    }

    @Test
    void prepare_newOrder_placedAtTheDeepestCladeOnItsLineage() {
        ArachnidIdentificationReceiver receiver = receiver(null);
        ProposedAnswer camelSpider = camelSpider();
        List<EolTaxon> taxa = new ArrayList<EolTaxon>(arachnidaTaxa());
        taxa.add(taxon(7, "Solifugae", "order", "1500"));

        ArachnidCatalogIdentification prepared = receiver.prepare(placed(camelSpider, placement(taxa)), null);

        assertThat(prepared.newOrder().name()).isEqualTo(ArachnidOrderName.of("solifugae"));
        assertThat(prepared.newOrder().placedIn()).isEqualTo(CladeName.of("arachnida"));
        assertThat(prepared.newOrder().description()).isEqualTo(Description.PLACEHOLDER);
        assertThat(violations("prepare.arachnidaOnLineage", Level.WARN)).as("the tree answered it").isZero();
        assertThat(violations("prepare.lineagePlaced", Level.INFO)).isZero();
    }

    @Test
    void prepare_lineageWithGenusButNoFamily_cutToTheOrder_missingRungCounted() {
        ArachnidIdentificationReceiver receiver = receiver(null);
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
        ArachnidIdentificationReceiver receiver = receiver(null);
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
        ArachnidIdentificationReceiver receiver = receiver(null);

        assertThatThrownBy(() -> receiver.prepare(placed(proposing(mite(), Map.of()), null), null))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void prepare_modelNamesMissingFamily_cutToTheOrder_countedAtWarn() {
        ArachnidIdentificationReceiver receiver = receiver(null);
        EolProposedLineage noFamily = new EolProposedLineage("Animalia", "Arachnida", "Araneae", null, "Misumena",
                "Misumena vatia");

        ArachnidCatalogIdentification prepared = receiver.prepare(placed(proposing(noFamily, Map.of()), null), null);

        assertThat(prepared.identified()).isEqualTo(ArachnidOrderName.of("araneae"));
        assertThat(violations("prepare.rungNamed.family", Level.WARN)).isEqualTo(1.0);
    }

    @Test
    void prepare_strategyNotAConstant_counted_thenTakenFromTheDescriptionCall() {
        ArachnidIdentificationReceiver receiver = receiver("AMBUSH");

        ArachnidCatalogIdentification prepared = receiver.prepare(placed(
                proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"SIT_AND_WAIT\"}")),
                misumenaPlacement("1153", "900000002", "900000003")), null);

        assertThat(prepared.newFamily().huntingStrategy()).isEqualTo(HuntingStrategy.AMBUSH);
        assertThat(violations("prepare.huntingStrategy", Level.WARN)).isEqualTo(1.0);
    }

    @Test
    void prepare_newOrderWithoutPlacement_arachnidaFloor_countedAtInfo() {
        ArachnidIdentificationReceiver receiver = receiver(null);

        ArachnidCatalogIdentification prepared = receiver.prepare(placed(camelSpider(), null), null);

        assertThat(prepared.newOrder().placedIn()).isEqualTo(CladeName.of("arachnida"));
        assertThat(violations("prepare.lineagePlaced", Level.INFO)).isEqualTo(1.0);
    }

    @Test
    void prepare_newOrderWhoseCladesStopAboveArachnida_arachnidaFloor_countedAtWarn() {
        ArachnidIdentificationReceiver receiver = receiver(null);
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
        ArachnidIdentificationReceiver receiver = receiver(null);
        EolPlacement misumena = misumenaPlacement("1153", null, "900000003");
        ArachnidCatalogIdentification prepared = receiver.prepare(placed(
                proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"AMBUSH\"}")), misumena), null);

        OnlineSource cited = receiver.pageCitation(
                new EntityRef(new ArachnidsDomain(), ArachnidSpeciesName.of("misumena-vatia")), misumena);

        assertThat(cited.name()).isEqualTo(CitationName.of("eol-misumena-vatia-900000003"));
        assertThat(prepared.citations()).extracting(RankCitation::source)
                .as("the identification path prepares the same citation").contains(cited);
    }

    @Test
    void prepare_stepWithoutPageId_noCitation_counted() {
        ArachnidIdentificationReceiver receiver = receiver(null);

        ArachnidCatalogIdentification prepared = receiver.prepare(placed(
                proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"AMBUSH\"}")),
                misumenaPlacement("1153", null, "900000003")), null);

        assertThat(prepared.citations()).extracting(citation -> citation.source().name())
                .containsExactly(CitationName.of("eol-testomisidae-900000001"),
                        CitationName.of("eol-misumena-vatia-900000003"));
        assertThat(violations("rankCitations.noPageId", Level.INFO)).as("the genus step has no page id")
                .isEqualTo(1.0);
    }

    @Test
    void commit_placedAnswer_returnsItsCitations_andWritesNone() {
        ArachnidIdentificationReceiver receiver = receiver(null);

        Catalogued kept = receiver.commit(receiver.prepare(placed(
                proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"AMBUSH\"}")),
                misumenaPlacement("1153", "900000002", "900000003")), null));

        assertThat(kept.citations()).extracting(RankCitation::rank).as("each new rank, top-down")
                .containsExactly(new EntityRef(new ArachnidsDomain(), ArachnidFamilyName.of("testomisidae")),
                        new EntityRef(new ArachnidsDomain(), ArachnidGenusName.of("misumena")),
                        new EntityRef(new ArachnidsDomain(), ArachnidSpeciesName.of("misumena-vatia")));
        assertThat(kept.citations()).allSatisfy(citation -> {
            assertThat(citation.note()).isEqualTo("Placed by the Encyclopedia of Life");
            assertThat(nte.get(CitationAssociationQuery.class).findBySubject(citation.rank()).stream().toList())
                    .as("the receiver writes none of them").isEmpty();
        });
    }

    @Test
    void prepare_notPlacedByEol_citesNothing() {
        ArachnidIdentificationReceiver receiver = receiver(null);

        ArachnidCatalogIdentification prepared = receiver.prepare(
                placed(proposing(spiderLineage(), Map.of()), null), null);

        assertThat(prepared.newSpecies()).as("new ranks, with no EOL page to cite").isNotNull();
        assertThat(prepared.citations()).isEmpty();
    }

    @Test
    void prepare_familyDescribedForItsStrategy_returnsItsPageThenItsFacts() {
        OnlineSource fact = factCitation("eol-fact-testomisidae-test", "900000001", "Testomisidae -- a TraitBank fact");
        writing("AMBUSH");
        ArachnidIdentificationReceiver receiver = receiverReading(pages -> RankFactsCollection.of(List.of(
                new EolRankFacts(EolPageId.of("900000001"), "Waits on flowers.", List.of(fact)))));

        Catalogued kept = receiver.commit(receiver.prepare(placed(proposing(modelLineage(), Map.of()),
                misumenaPlacement("1153", "900000002", "900000003")), null));

        EntityRef family = new EntityRef(new ArachnidsDomain(), ArachnidFamilyName.of("testomisidae"));
        assertThat(kept.citations()).extracting(citation -> citation.source().name())
                .as("the family's page, its fact, then the ranks below it")
                .containsExactly(CitationName.of("eol-testomisidae-900000001"), fact.name(),
                        CitationName.of("eol-misumena-900000002"), CitationName.of("eol-misumena-vatia-900000003"));
        assertThat(kept.citations().get(0).rank()).isEqualTo(family);
        assertThat(kept.citations().get(0).note()).isEqualTo("Placed by the Encyclopedia of Life");
        assertThat(kept.citations().get(1)).isEqualTo(new RankCitation(family, fact, ArachnidRankDescriber.FACT_NOTE));
    }

    @Test
    void prepare_familyDescribedForItsStrategy_aFactCitationThatBreaksItsRules_isLeftOut_andTheFamilyIsSaved() {
        OnlineSource untitled = factCitation("eol-fact-untitled", "900000001", "");
        OnlineSource valid = factCitation("eol-fact-valid", "900000001", "A valid fact");
        writing("AMBUSH");
        ArachnidIdentificationReceiver receiver = receiverReading(pages -> RankFactsCollection.of(List.of(
                new EolRankFacts(EolPageId.of("900000001"), "Waits on flowers.", List.of(untitled, valid)))));

        Catalogued kept = receiver.commit(receiver.prepare(placed(proposing(modelLineage(), Map.of()),
                misumenaPlacement("1153", "900000002", "900000003")), null));

        assertThat(kept.citations()).extracting(citation -> citation.source().name())
                .as("the untitled fact is left out, the rest stand")
                .containsExactly(CitationName.of("eol-testomisidae-900000001"), valid.name(),
                        CitationName.of("eol-misumena-900000002"), CitationName.of("eol-misumena-vatia-900000003"));
        assertThat(query.families().getByName(ArachnidFamilyName.of("testomisidae"))).isPresent();
        assertThat(violations("rankCitations.cited.title", Level.WARN)).isEqualTo(1.0);
    }

    // ----- the rank source -----

    @Test
    void prepare_whenTheRankSourceFails_describesTheFamilyFromItsLineageAndNotesTheFailure() {
        EolRankSource failing = pages -> {
            throw new IllegalStateException("EOL is down");
        };
        writing("AMBUSH");
        ArachnidIdentificationReceiver receiver = receiverReading(failing);

        receiver.prepare(placed(proposing(modelLineage(), Map.of()),
                misumenaPlacement("1153", "900000002", "900000003")), null);

        assertThat(model().userPrompts()).as("the family's own call is described from its lineage")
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
        writing(null);
        ArachnidIdentificationReceiver receiver = receiverReading(counting);

        receiver.prepare(placed(proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"AMBUSH\"}")),
                misumenaPlacement("1153", "900000002", "900000003")), null);

        assertThat(reads).as("no required-field call, so no EOL facts").isEmpty();
    }

    // ----- the catalogue write -----

    @Test
    void commit_returnsSpeciesEntityRef() {
        ArachnidIdentificationReceiver receiver = receiver(null);
        ArachnidCatalogIdentification prepared = receiver.prepare(placed(
                proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"AMBUSH\"}")),
                misumenaPlacement("1153", "900000002", "900000003")), null);

        EntityRef landing = receiver.commit(prepared).landed();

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
        ArachnidIdentificationReceiver receiver = receiver("WEB_BUILDER");

        EntityRef landing = receiver.commit(receiver.prepare(placed(proposing(modelLineage(), Map.of()),
                misumenaPlacement("1153", "900000002", "900000003")), null)).landed();

        assertThat(landing.name()).isEqualTo(ArachnidSpeciesName.of("misumena-vatia"));
        assertThat(query.families().getByName(ArachnidFamilyName.of("testomisidae")).orElseThrow().huntingStrategy())
                .isEqualTo(HuntingStrategy.WEB_BUILDER);
    }

    // ----- the background description -----

    @Test
    void newRanks_areSavedAsPlaceholders_andRequestedOnce() {
        List<ArachnidRanksToDescribe> requested = new ArrayList<ArachnidRanksToDescribe>();
        nte.get(DomainEvents.class).onRequest(ArachnidRanksToDescribe.class, requested::add);
        ArachnidIdentificationReceiver receiver = receiver(null);

        receiver.commit(receiver.prepare(placed(
                proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"AMBUSH\"}")),
                misumenaPlacement("1153", "900000002", "900000003")), null));

        assertThat(requested).singleElement().satisfies(event -> assertThat(event.ranks())
                .containsExactlyInAnyOrder(ArachnidFamilyName.of("testomisidae"), ArachnidGenusName.of("misumena"),
                        ArachnidSpeciesName.of("misumena-vatia")));
        assertThat(query.families().getByName(ArachnidFamilyName.of("testomisidae")).orElseThrow().description())
                .isEqualTo(Description.PLACEHOLDER);
        assertThat(query.genera().getByName(ArachnidGenusName.of("misumena")).orElseThrow().description())
                .isEqualTo(Description.PLACEHOLDER);
        assertThat(query.species().getByName(ArachnidSpeciesName.of("misumena-vatia")).orElseThrow().description())
                .as("the identified rank too").isEqualTo(Description.PLACEHOLDER);
    }

    @Test
    void newSpecies_underDescribedParents_isTheOnlyRankRequested() {
        List<ArachnidRanksToDescribe> requested = new ArrayList<ArachnidRanksToDescribe>();
        nte.get(DomainEvents.class).onRequest(ArachnidRanksToDescribe.class, requested::add);
        ArachnidIdentificationReceiver receiver = receiver(null);
        EolProposedLineage known = new EolProposedLineage("Animalia", "Arachnida", "Araneae", "Thomisidae",
                "Misumessus", "Misumessus testensis");

        receiver.commit(receiver.prepare(placed(proposing(known, Map.of()), null), null));

        assertThat(requested).singleElement().satisfies(event -> assertThat(event.ranks())
                .containsExactly(ArachnidSpeciesName.of("misumessus-testensis")));
    }

    @Test
    void cataloguedPlaceholderParent_isQueued() {
        ArachnidIdentificationReceiver receiver = receiver(null);
        ArachnidFamily thomisidae = query.families().getByName(ArachnidFamilyName.of("thomisidae")).orElseThrow();
        nte.get(ArachnidCommand.class).families()
                .update(thomisidae.withDescription(Description.PLACEHOLDER));
        List<ArachnidRanksToDescribe> requested = new ArrayList<ArachnidRanksToDescribe>();
        nte.get(DomainEvents.class).onRequest(ArachnidRanksToDescribe.class, requested::add);
        EolProposedLineage known = new EolProposedLineage("Animalia", "Arachnida", "Araneae", "Thomisidae",
                "Misumessus", "Misumessus testensis");

        receiver.commit(receiver.prepare(placed(proposing(known, Map.of()), null), null));

        assertThat(requested).singleElement().satisfies(event -> assertThat(event.ranks())
                .containsExactlyInAnyOrder(ArachnidFamilyName.of("thomisidae"),
                        ArachnidSpeciesName.of("misumessus-testensis")));
    }

    @Test
    void aFamilyWithoutStrategy_isDescribedInline_andNotQueued() {
        List<ArachnidRanksToDescribe> requested = new ArrayList<ArachnidRanksToDescribe>();
        nte.get(DomainEvents.class).onRequest(ArachnidRanksToDescribe.class, requested::add);
        ArachnidIdentificationReceiver receiver = receiver("AMBUSH");

        receiver.commit(receiver.prepare(placed(proposing(modelLineage(), Map.of()),
                misumenaPlacement("1153", "900000002", "900000003")), null));

        assertThat(model().userPrompts()).singleElement().satisfies(prompt -> assertThat(prompt).startsWith("Taxon: Testomisidae"));
        assertThat(requested).singleElement().satisfies(event -> assertThat(event.ranks())
                .containsExactlyInAnyOrder(ArachnidGenusName.of("misumena"),
                        ArachnidSpeciesName.of("misumena-vatia")));
        assertThat(query.families().getByName(ArachnidFamilyName.of("testomisidae")).orElseThrow().description()
                .preschool()).isEqualTo(TextGenerationServiceMock.written("Testomisidae", "descriptionPreschool"));
    }

    @Test
    void anIdentifiedFamilyWithoutStrategy_keepsTheTextItsCallWrote_andCitesItsFacts() {
        OnlineSource fact = factCitation("eol-fact-testomisidae-test", "900000001", "Testomisidae -- a TraitBank fact");
        writing("AMBUSH");
        ArachnidIdentificationReceiver receiver = receiverReading(pages -> RankFactsCollection.of(List.of(
                new EolRankFacts(EolPageId.of("900000001"), "Waits on flowers.", List.of(fact)))));
        ProposedAnswer proposed = proposing(modelLineage(), Map.of());
        ProposedAnswer family = new ProposedAnswer(proposed.lineage(), "FAMILY", proposed.commonName(),
                proposed.confidence(), proposed.evidence(), proposed.alternatives(), null, null, Map.of());

        ArachnidCatalogIdentification prepared = receiver.prepare(placed(family,
                misumenaPlacement("1153", "900000002", "900000003")), null);

        assertThat(prepared.identified()).isEqualTo(ArachnidFamilyName.of("testomisidae"));
        assertThat(prepared.newFamily().description().preschool())
                .isEqualTo(TextGenerationServiceMock.written("Testomisidae", "descriptionPreschool"));
        assertThat(prepared.newFamily().commonNames()).isEmpty();
        assertThat(prepared.toDescribe()).as("it holds real text").isEmpty();
        assertThat(prepared.citations()).extracting(RankCitation::source).contains(fact);
    }

    @Test
    void aFamilyWithTheModelsStrategy_isQueued() {
        List<ArachnidRanksToDescribe> requested = new ArrayList<ArachnidRanksToDescribe>();
        nte.get(DomainEvents.class).onRequest(ArachnidRanksToDescribe.class, requested::add);
        ArachnidIdentificationReceiver receiver = receiver(null);

        receiver.commit(receiver.prepare(placed(
                proposing(modelLineage(), Map.of("arachnid", "{\"huntingStrategy\":\"AMBUSH\"}")),
                misumenaPlacement("1153", "900000002", "900000003")), null));

        assertThat(model().userPrompts()).isEmpty();
        assertThat(requested).singleElement().satisfies(event -> assertThat(event.ranks())
                .contains(ArachnidFamilyName.of("testomisidae")));
    }

    @Test
    void aNewOrderWithANewFamilyAndNoStrategy_isCutToTheOrder_savedAsPlaceholder_andQueued() {
        List<ArachnidRanksToDescribe> requested = new ArrayList<ArachnidRanksToDescribe>();
        nte.get(DomainEvents.class).onRequest(ArachnidRanksToDescribe.class, requested::add);
        ArachnidIdentificationReceiver receiver = receiver(null);
        List<EolTaxon> taxa = new ArrayList<EolTaxon>(arachnidaTaxa());
        taxa.add(taxon(6, "Testopiliones", "order", "1179"));
        taxa.add(taxon(7, "Testphalangiidae", "family", "900000005"));
        taxa.add(taxon(8, "Testphalangium", "genus", "900000006"));
        taxa.add(taxon(9, "Testphalangium testum", "species", "900000007"));
        EolProposedLineage model = new EolProposedLineage("Animalia", "Arachnida", "Testopiliones",
                "Testphalangiidae", "Testphalangium", "Testphalangium testum");

        EntityRef landing = receiver.commit(receiver.prepare(placed(proposing(model, Map.of()), placement(taxa)),
                null)).landed();

        ArachnidOrderName order = ArachnidOrderName.of("testopiliones");
        assertThat(landing.name()).isEqualTo(order);
        assertThat(query.families().getByName(ArachnidFamilyName.of("testphalangiidae"))).isEmpty();
        assertThat(query.orders().getByName(order).orElseThrow().description())
                .isEqualTo(Description.PLACEHOLDER);
        assertThat(requested).singleElement().satisfies(event -> assertThat(event.ranks()).containsExactly(order));
    }

    @Test
    void identifiedCataloguedPlaceholderRank_isQueued() {
        ArachnidIdentificationReceiver receiver = receiver(null);
        ArachnidFamily stored = query.families().getByName(ArachnidFamilyName.of("thomisidae")).orElseThrow();
        nte.get(ArachnidCommand.class).families().update(stored.withDescription(Description.PLACEHOLDER));
        List<ArachnidRanksToDescribe> requested = new ArrayList<ArachnidRanksToDescribe>();
        nte.get(DomainEvents.class).onRequest(ArachnidRanksToDescribe.class, requested::add);
        ProposedAnswer proposed = proposing(new EolProposedLineage("Animalia", "Arachnida", "Araneae", "Thomisidae", null, null), Map.of());
        ProposedAnswer family = new ProposedAnswer(proposed.lineage(), "FAMILY", proposed.commonName(),
                proposed.confidence(), proposed.evidence(), proposed.alternatives(), proposed.referenceUrl(), null, proposed.extrasJson());

        receiver.commit(receiver.prepare(placed(family, null), null));

        assertThat(requested).singleElement().satisfies(event -> assertThat(event.ranks())
                .containsExactly(ArachnidFamilyName.of("thomisidae")));
    }

    // ----- an EOL page a naturalist named -----

    @Test
    void catalogued_returnsHeldRank() {
        ArachnidIdentificationReceiver receiver = receiver(null);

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
        ArachnidIdentificationReceiver receiver = receiver(null);

        assertThatThrownBy(() -> receiver.catalogued(accentedMisumena()))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageName");

        assertThat(violations("catalogued.pageName", Level.ERROR)).isEqualTo(1.0);
    }

    @Test
    void prepare_aPlacedNameTheCatalogueCannotSlug_isRefusedBeforeAnyRead() {
        ArachnidIdentificationReceiver receiver = receiver("AMBUSH");

        assertThatThrownBy(() -> receiver.prepare(placed(proposing(spiderLineage(), Map.of()), accentedMisumena()),
                null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageName");

        assertThat(violations("prepare.pageName", Level.ERROR)).isEqualTo(1.0);
        assertThat(model().userPrompts()).isEmpty();
    }

    @Test
    void pagePrepare_aNameTheCatalogueCannotSlug_isRefusedBeforeTheModelCall() {
        ArachnidIdentificationReceiver receiver = receiver("AMBUSH");
        List<String> charges = new ArrayList<String>();

        assertThatThrownBy(() -> receiver.prepare(new PagePlacement(accentedMisumena(), NaturalistName.of("pat")),
                () -> charges.add("charge")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageName");

        assertThat(charges).as("nothing charged").isEmpty();
        assertThat(model().userPrompts()).isEmpty();
        assertThat(violations("prepare.pageName", Level.ERROR)).isEqualTo(1.0);
    }

    @Test
    void pageSpecies_describedInline() {
        OnlineSource fact = factCitation("eol-fact-misumena-vatia-test", "1253632",
                "Misumena vatia -- a TraitBank fact");
        // the test hierarchy holds no TraitBank fact for the species' page: a source that has one
        EolRankSource withFacts = pages -> RankFactsCollection.of(pages.contains(EolPageId.of("1253632"))
                ? List.of(new EolRankFacts(EolPageId.of("1253632"), "Lives on flowers.", List.of(fact)))
                : List.of());
        writing(null);
        ArachnidIdentificationReceiver receiver = receiverReading(withFacts);
        List<ArachnidRanksToDescribe> requested = new ArrayList<ArachnidRanksToDescribe>();
        nte.get(DomainEvents.class).onRequest(ArachnidRanksToDescribe.class, requested::add);

        ArachnidCatalogIdentification prepared = receiver.prepare(page("1253632"), NO_CHARGE);

        ArachnidSpeciesName species = ArachnidSpeciesName.of("misumena-vatia");
        ArachnidGenusName genus = ArachnidGenusName.of("misumena");
        assertThat(prepared.newOrder()).as("Araneae is catalogued").isNull();
        assertThat(prepared.newFamily()).as("Thomisidae is catalogued: the catalogue wins").isNull();
        assertThat(prepared.newGenus().name()).isEqualTo(genus);
        assertThat(prepared.newGenus().familyName()).isEqualTo(ArachnidFamilyName.of("thomisidae"));
        assertThat(prepared.newGenus().description()).isEqualTo(Description.PLACEHOLDER);
        assertThat(prepared.newSpecies().name()).isEqualTo(species);
        assertThat(prepared.newSpecies().description().preschool()).isEqualTo(TextGenerationServiceMock.written("Misumena vatia", "descriptionPreschool"));
        assertThat(prepared.newSpecies().commonNames()).isEmpty();
        assertThat(prepared.newSpecies().sightingNotes()).isNull();
        assertThat(prepared.identified()).isEqualTo(species);
        assertThat(prepared.toDescribe()).as("the new genus, never the identified species").containsExactly(genus);
        assertThat(model().userPrompts()).as("one text call: the species").singleElement()
                .satisfies(prompt -> assertThat(prompt).startsWith("Taxon: Misumena vatia"));
        CitationAssociationQuery associations = nte.get(CitationAssociationQuery.class);
        assertThat(associations.findByCitationName(fact.name()).size()).as("nothing is cited before the write")
                .isZero();

        Catalogued kept = receiver.commit(prepared);

        assertThat(kept.landed()).isEqualTo(new EntityRef(new ArachnidsDomain(), species));
        assertThat(query.species().getByName(species).orElseThrow().description().preschool())
                .isEqualTo(TextGenerationServiceMock.written("Misumena vatia", "descriptionPreschool"));
        assertThat(query.species().getByName(species).orElseThrow().eolPage()).as("the page the naturalist named")
                .isEqualTo(EolPageId.of("1253632"));
        assertThat(query.genera().getByName(genus).orElseThrow().eolPage()).as("the new genus, its step's page")
                .isEqualTo(prepared.newGenus().eolPage()).isNotNull();
        EntityRef landed = new EntityRef(new ArachnidsDomain(), species);
        assertThat(kept.citations()).as("the fact alone: no vision citation on the page path")
                .containsExactly(new RankCitation(landed, fact, ArachnidRankDescriber.FACT_NOTE));
        assertThat(associations.findBySubject(landed).stream().toList()).as("the receiver writes none of them")
                .isEmpty();
        assertThat(requested).singleElement().satisfies(event -> assertThat(event.ranks()).containsExactly(genus));
    }

    @Test
    void pageSpecies_aFactCitationThatBreaksItsRules_isLeftOut_andTheRankIsSaved() {
        OnlineSource untitled = factCitation("eol-fact-untitled", "1253632", "");
        OnlineSource valid = factCitation("eol-fact-valid", "1253632", "A valid fact");
        writing(null);
        ArachnidIdentificationReceiver receiver = receiverReading(pages -> RankFactsCollection.of(List.of(
                new EolRankFacts(EolPageId.of("1253632"), "Lives on flowers.", List.of(untitled, valid)))));

        Catalogued kept = receiver.commit(receiver.prepare(page("1253632"), NO_CHARGE));

        assertThat(kept.citations()).extracting(RankCitation::source).containsExactly(valid);
        assertThat(query.species().getByName(ArachnidSpeciesName.of("misumena-vatia"))).isPresent();
        assertThat(violations("validCitations.citation.source.title", Level.WARN)).isEqualTo(1.0);
    }

    @Test
    void pageSpecies_underANewFamily_citesTheFamilysFactsThenItsOwn() {
        OnlineSource familyFact = factCitation("eol-fact-family", "900000001", "A family fact");
        OnlineSource speciesFact = factCitation("eol-fact-species", "900000003", "A species fact");
        writing("AMBUSH");
        ArachnidIdentificationReceiver receiver = receiverReading(pages -> RankFactsCollection.of(List.of(
                new EolRankFacts(EolPageId.of("900000003"), "Lives on flowers.", List.of(speciesFact)),
                new EolRankFacts(EolPageId.of("900000001"), "Waits on flowers.", List.of(familyFact)))));

        ArachnidCatalogIdentification prepared = receiver.prepare(new PagePlacement(
                misumenaPlacement("1153", "900000002", "900000003"), NaturalistName.of("pat")), NO_CHARGE);

        assertThat(prepared.citations()).containsExactly(
                new RankCitation(new EntityRef(new ArachnidsDomain(), ArachnidFamilyName.of("testomisidae")),
                        familyFact, ArachnidRankDescriber.FACT_NOTE),
                new RankCitation(new EntityRef(new ArachnidsDomain(), ArachnidSpeciesName.of("misumena-vatia")),
                        speciesFact, ArachnidRankDescriber.FACT_NOTE));
    }

    private static OnlineSource factCitation(String name, String page, String title) {
        return Eol.citation(CitationName.of(name), EolPageId.of(page), title, null, null, null);
    }

    @Test
    void pageFamily_withStrategy_describedInline_notQueued() {
        ArachnidIdentificationReceiver receiver = pageReceiver("WEB_BUILDER");

        ArachnidCatalogIdentification prepared = receiver.prepare(page("8785"), NO_CHARGE);

        ArachnidFamilyName hypochilidae = ArachnidFamilyName.of("hypochilidae");
        assertThat(prepared.newFamily().name()).isEqualTo(hypochilidae);
        assertThat(prepared.newFamily().orderName()).isEqualTo(ArachnidOrderName.of("araneae"));
        assertThat(prepared.newFamily().huntingStrategy()).as("from its describe call")
                .isEqualTo(HuntingStrategy.WEB_BUILDER);
        assertThat(prepared.newFamily().description().preschool()).isEqualTo(TextGenerationServiceMock.written("Hypochilidae", "descriptionPreschool"));
        assertThat(prepared.newFamily().commonNames()).isEmpty();
        assertThat(prepared.identified()).isEqualTo(hypochilidae);
        assertThat(prepared.toDescribe()).isEmpty();
        assertThat(model().userPrompts()).singleElement().satisfies(prompt -> assertThat(prompt).startsWith("Taxon: Hypochilidae"));
    }

    @Test
    void pageFamily_withoutStrategy_refused() {
        ArachnidIdentificationReceiver receiver = pageReceiver(null);

        assertThatThrownBy(() -> receiver.prepare(page("8785"), NO_CHARGE))
                .as("never cut to the order").isInstanceOf(InvariantViolationException.class);
        assertThat(violations("prepare.huntingStrategyNamed", Level.ERROR)).isEqualTo(1.0);
        assertThat(model().userPrompts()).hasSize(1);
    }

    @Test
    void pageSpecies_lineageWithoutItsGenus_refused() {
        ArachnidIdentificationReceiver receiver = pageReceiver(null);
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
        List<Integer> modelCallsAtCharge = new ArrayList<Integer>();
        ArachnidIdentificationReceiver receiver = pageReceiver("WEB_BUILDER");

        receiver.prepare(page("8785"), () -> modelCallsAtCharge.add(model().receivedCalls().size()));

        assertThat(modelCallsAtCharge).as("charged once, before the model is called").containsExactly(0);
        assertThat(model().receivedCalls()).hasSize(1);
    }

    @Test
    void pageRefusedOnItsData_neverRunsBeforeModelCall() {
        ArachnidIdentificationReceiver receiver = pageReceiver(null);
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
        assertThat(model().userPrompts()).isEmpty();
    }

    @Test
    void budgetRefusal_makesNoTextGenerationCall() {
        ArachnidIdentificationReceiver receiver = pageReceiver("WEB_BUILDER");
        IllegalStateException overBudget = new IllegalStateException("over budget");

        assertThatThrownBy(() -> receiver.prepare(page("8785"), () -> {
            throw overBudget;
        })).isSameAs(overBudget);

        assertThat(model().userPrompts()).isEmpty();
    }

    // ----- one name for the identified rank: catalogued finds what prepare created -----

    @Test
    void catalogued_findsTheSpeciesAPageCreated_evenWhenItsCanonicalNameCarriesASubgenus() {
        ArachnidIdentificationReceiver receiver = pageReceiver(null);
        EolPlacement real = pagePlacement("1253632");
        EolTaxon taxon = real.placed();
        // EOL spells some species with their subgenus; the catalogue names a species by genus and epithet
        EolPlacement subgenus = new EolPlacement(new EolTaxon(taxon.name(), taxon.parent(), taxon.scientificName(),
                "Misumena (Misumena) vatia", taxon.authorship(), taxon.rank(), taxon.pageId(), taxon.landmark(),
                taxon.provenance()), real.lineage(), real.findings(), real.release());

        EntityRef landed = receiver.commit(receiver.prepare(new PagePlacement(subgenus, NaturalistName.of("pat")),
                NO_CHARGE)).landed();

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

    /** The graph's language model: scripted before a call, read after it. */
    private TextGenerationServiceMock model() {
        return nte.get(TextGenerationServiceMock.class);
    }

    /** The graph's receiver for a photo, whose every model call asks for the hunting strategy. */
    private ArachnidIdentificationReceiver receiver(@Nullable String strategy) {
        everyCallAsksForTheStrategy = true;
        return pageReceiver(strategy);
    }

    /** The graph's receiver for a page, with a model that writes descriptions and {@code strategy} when given. */
    private ArachnidIdentificationReceiver pageReceiver(@Nullable String strategy) {
        writing(strategy);
        return nte.get(ArachnidIdentificationReceiver.class);
    }

    /** The graph's receiver, built by hand so that it and its describer read EOL's facts from {@code rankSource}. */
    private ArachnidIdentificationReceiver receiverReading(EolRankSource rankSource) {
        ArachnidRankDescriber describer = new ArachnidRankDescriber(nte.get(EolHierarchyQuery.class), rankSource,
                nte.get(LibraryCommand.class), nte.get(RankDescriptionWriter.class));
        return new ArachnidIdentificationReceiver(query, nte.get(TreeOfLifeQuery.class),
                nte.get(ArachnidCatalogIdentificationTransaction.class), rankSource, nte.get(DomainEvents.class),
                describer, nte.get(RankDescriptionWriter.class));
    }

    /** The graph's model, writing the hunting strategy given, or leaving it out when that is null. */
    private TextGenerationServiceMock writing(@Nullable String strategy) {
        TextGenerationServiceMock model = model().leaveOut("features");
        return strategy == null ? model.leaveOut("huntingStrategy") : model.fill("huntingStrategy", strategy);
    }

    private boolean everyCallAsksForTheStrategy;

    /** Whatever a test asks of the model, it asks as an arachnologist, and for a photo with the hunting strategy. */
    @AfterEach
    void everyCallAsksAnArachnologist() {
        assertThat(model().receivedCalls()).allSatisfy(call -> {
            assertThat(call.systemPrompt()).contains("expert arachnologist");
            if (everyCallAsksForTheStrategy) {
                assertThat(call.tool().parametersJson()).contains("huntingStrategy");
            }
        });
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
                "ORDER", "Camel Spider", 0.8, "Huge chelicerae", List.of(), null, null, Map.of());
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
        return new ProposedAnswer(lineage, "SPECIES", "Goldenrod Crab Spider", 0.9,
                "White body, red side stripes, crab-like front legs", List.of(), null, null,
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
