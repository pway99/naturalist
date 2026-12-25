package com.naturalist.plants;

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
import com.naturalist.library.TreeOfLifeQuery;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MeterNames;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicOrder;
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
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The plants receiver: names from EOL's lineage (or the model's), the new ranks a batched existence read leaves, a new
 * species' required growth habit and life cycle (cut to the genus without them), the new order's clade, and EOL
 * citations.
 *
 * <p>Fagales, Fagaceae and Quercus are not in the plants seed, so the coast live oak brings a whole new chain; Lamiales
 * and Lamiaceae are. The model's own names differ from EOL's on purpose, to show which are kept.
 */
class PlantIdentificationReceiverTest {

    private static final EolProvenance PROVENANCE = new EolProvenance("dh-3-2", "EOL", null);

    private static final Description WRITTEN = new Description(
            "A big oak tree that stays green all year.",
            "Its prickly leaves curl under, and squirrels bury its acorns.",
            "An evergreen oak of California's coast with holly-like, convex leaves.",
            "A red-oak-group evergreen Quercus of the California Floristic Province with convex, spinose leaves.");

    private static final String BOTH_FIELDS = "{\"growthHabit\":\"TREE\",\"lifeCycle\":\"PERENNIAL\"}";

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    PlantQuery query;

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
    void declaresThePlantsDomainAnchorSpaceAndExpert() throws Exception {
        PlantIdentificationReceiver receiver = receiver(null, null);

        assertThat(receiver.domain()).isEqualTo(new PlantsDomain());
        assertThat(receiver.anchor()).isEqualTo("Archaeplastida");
        assertThat(receiver.anchorAliases()).containsExactlyInAnyOrder("Plantae", "Archaeplastida");
        assertThat(receiver.expertWord()).isEqualTo("botanist");
        assertThat(receiver.alwaysExplainRouting()).isFalse();
        assertThat(receiver.followUp(placed(proposing(oakLineage(), Map.of()), null))).isEmpty();
        ReceiverExtras extras = receiver.extras().orElseThrow();
        assertThat(extras.key()).isEqualTo("plant");
        assertThat(constants(extras, "growthHabit"))
                .containsExactly("TREE", "SHRUB", "SUBSHRUB", "FORB_HERB", "GRAMINOID", "VINE");
        assertThat(constants(extras, "lifeCycle")).containsExactly("ANNUAL", "BIENNIAL", "PERENNIAL");
    }

    // ----- names -----

    @Test
    void prepare_quercusAgrifolia_namesFromEol() {
        PlantIdentificationReceiver receiver = receiver(null, null);

        PlantCatalogIdentification prepared = receiver.prepare(placed(
                proposing(modelLineage(), Map.of("plant", BOTH_FIELDS)), oakPlacement("47119566")), null);

        PlantSpeciesName species = PlantSpeciesName.of("quercus-agrifolia");
        assertThat(prepared.newOrder().name()).isEqualTo(PlantOrderName.of("fagales"));
        assertThat(prepared.newOrder().placedIn()).as("the deepest clade above Fagales")
                .isEqualTo(CladeName.of("rosids"));
        assertThat(prepared.newOrder().description()).as("saved as the placeholder, described in the background")
                .isEqualTo(Description.PLACEHOLDER);
        assertThat(prepared.newFamily().name()).isEqualTo(PlantFamilyName.of("fagaceae"));
        assertThat(prepared.newFamily().orderName()).isEqualTo(PlantOrderName.of("fagales"));
        assertThat(prepared.newGenus().name()).isEqualTo(PlantGenusName.of("quercus"));
        assertThat(prepared.newGenus().familyName()).isEqualTo(PlantFamilyName.of("fagaceae"));
        assertThat(prepared.newSpecies().name()).isEqualTo(species);
        assertThat(prepared.newSpecies().genusName()).isEqualTo(PlantGenusName.of("quercus"));
        assertThat(prepared.newSpecies().description()).as("no text of the reply is saved")
                .isEqualTo(Description.PLACEHOLDER);
        assertThat(prepared.newSpecies().commonNames()).isEmpty();
        assertThat(prepared.newSpecies().growthHabit()).as("the model's plant block").isEqualTo(GrowthHabit.TREE);
        assertThat(prepared.newSpecies().lifeCycle()).isEqualTo(LifeCycle.PERENNIAL);
        assertThat(prepared.newSpecies().nativeBioregions()).isEmpty();
        assertThat(prepared.identified()).isEqualTo(species);
        assertThat(prepared.toDescribe()).as("every new rank, the identified species included")
                .containsExactlyInAnyOrder(PlantOrderName.of("fagales"), PlantFamilyName.of("fagaceae"),
                        PlantGenusName.of("quercus"), species);
        assertThat(model().userPrompts()).as("no text call runs in prepare when the model named the growth habit and life cycle")
                .isEmpty();
    }

    @Test
    void prepare_placed_eachNewRankHoldsItsLineageStepsPage() {
        PlantIdentificationReceiver receiver = receiver(null, null);

        PlantCatalogIdentification prepared = receiver.prepare(placed(
                proposing(modelLineage(), Map.of("plant", BOTH_FIELDS)), oakPlacement("47119566")), null);

        assertThat(prepared.newOrder().eolPage()).isEqualTo(EolPageId.of("4072"));
        assertThat(prepared.newFamily().eolPage()).isEqualTo(EolPageId.of("4197"));
        assertThat(prepared.newGenus().eolPage()).isEqualTo(EolPageId.of("47119566"));
        assertThat(prepared.newSpecies().eolPage()).isEqualTo(EolPageId.of("1151806"));
        receiver.commit(prepared);
        assertThat(query.species().getByName(PlantSpeciesName.of("quercus-agrifolia")).orElseThrow().eolPage())
                .as("the identified rank is written with its page").isEqualTo(EolPageId.of("1151806"));
        assertThat(query.genera().getByName(PlantGenusName.of("quercus")).orElseThrow().eolPage())
                .as("and so is each new parent").isEqualTo(EolPageId.of("47119566"));
    }

    @Test
    void prepare_noPlacement_usesModelNames() {
        PlantIdentificationReceiver receiver = receiver(null, null);
        EolProposedLineage mint = new EolProposedLineage("Plantae", "Magnoliopsida", "Lamiales", "Lamiaceae",
                "Testmentha", "Testmentha aquatica");

        PlantCatalogIdentification prepared = receiver.prepare(placed(proposing(mint, Map.of("plant",
                "{\"growthHabit\":\"FORB_HERB\",\"lifeCycle\":\"PERENNIAL\"}")), null), null);

        assertThat(prepared.newFamily()).as("Lamiaceae is in the catalogue").isNull();
        assertThat(prepared.newGenus().name()).isEqualTo(PlantGenusName.of("testmentha"));
        assertThat(prepared.newGenus().familyName()).isEqualTo(PlantFamilyName.of("lamiaceae"));
        assertThat(prepared.newSpecies().name()).isEqualTo(PlantSpeciesName.of("testmentha-aquatica"));
        assertThat(prepared.newSpecies().growthHabit()).isEqualTo(GrowthHabit.FORB_HERB);
        assertThat(prepared.toDescribe()).as("the new genus and species")
                .containsExactlyInAnyOrder(PlantGenusName.of("testmentha"), PlantSpeciesName.of("testmentha-aquatica"));
        assertThat(prepared.newGenus().eolPage()).as("the model's own names carry no page").isNull();
        assertThat(prepared.newSpecies().eolPage()).isNull();
        assertThat(model().userPrompts()).isEmpty();
    }

    @Test
    void prepare_lineageWithGenusButNoFamily_cutToTheOrder_missingRungCounted() {
        PlantIdentificationReceiver receiver = receiver(null, null);
        List<EolTaxon> taxa = new ArrayList<EolTaxon>(rosidTaxa());
        taxa.add(taxon(20, "Fagales", "order", "4072"));
        taxa.add(taxon(22, "Quercus", "genus", "47119566"));
        taxa.add(taxon(23, "Quercus agrifolia", "species", "1151806"));

        PlantCatalogIdentification prepared = receiver.prepare(placed(
                proposing(modelLineage(), Map.of("plant", BOTH_FIELDS)), placement(taxa)), null);

        assertThat(prepared.identified()).as("the model's Fagaceae never fills EOL's gap")
                .isEqualTo(PlantOrderName.of("fagales"));
        assertThat(prepared.newFamily()).isNull();
        assertThat(prepared.newSpecies()).isNull();
        assertThat(violations("prepare.rungNamed.family", Level.INFO)).isEqualTo(1.0);
    }

    @Test
    void prepare_placedLineageWithoutAnOrder_refusedAsUnplaceable() {
        PlantIdentificationReceiver receiver = receiver(null, null);
        List<EolTaxon> taxa = new ArrayList<EolTaxon>(rosidTaxa());
        taxa.add(taxon(21, "Testaceae", "family", "900000011"));

        assertThatThrownBy(() -> receiver.prepare(placed(proposing(modelLineage(), Map.of()), placement(taxa)), null))
                .isInstanceOfSatisfying(IdentificationRefused.class, refused ->
                        assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.UNPLACEABLE));
        assertThat(violations("prepare.orderPlaced", Level.ERROR)).isEqualTo(1.0);
    }

    @Test
    void prepare_noPlacement_modelNamedNoOrder_isAFault() {
        PlantIdentificationReceiver receiver = receiver(null, null);
        EolProposedLineage noOrder = new EolProposedLineage("Plantae", "Magnoliopsida", null, "Fagaceae", "Quercus",
                "Quercus agrifolia");

        assertThatThrownBy(() -> receiver.prepare(placed(proposing(noOrder, Map.of()), null), null))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void prepare_modelNamesMissingFamily_cutToTheOrder_countedAtWarn() {
        PlantIdentificationReceiver receiver = receiver(null, null);
        EolProposedLineage noFamily = new EolProposedLineage("Plantae", "Magnoliopsida", "Lamiales", null, "Thymus",
                "Thymus vulgaris");

        PlantCatalogIdentification prepared = receiver.prepare(placed(proposing(noFamily, Map.of()), null), null);

        assertThat(prepared.identified()).isEqualTo(PlantOrderName.of("lamiales"));
        assertThat(violations("prepare.rungNamed.family", Level.WARN)).isEqualTo(1.0);
    }

    // ----- the required growth habit and life cycle -----

    @Test
    void prepare_modelFilledInsectExtras_growthHabitFromDescriptionCall() {
        PlantIdentificationReceiver receiver = receiver("TREE", "PERENNIAL");

        PlantCatalogIdentification prepared = receiver.prepare(placed(
                proposing(modelLineage(), Map.of("insect", "{\"guilds\":[\"HERBIVORE\"],\"beneficial\":false}")),
                oakPlacement("47119566")), null);

        assertThat(prepared.newSpecies().growthHabit()).isEqualTo(GrowthHabit.TREE);
        assertThat(prepared.newSpecies().lifeCycle()).isEqualTo(LifeCycle.PERENNIAL);
        assertThat(prepared.newSpecies().description()).as("the call fills the fields, not the description")
                .isEqualTo(Description.PLACEHOLDER);
        assertThat(model().userPrompts()).as("one call for the species alone; its parents are described in the background")
                .singleElement().satisfies(prompt -> assertThat(prompt).startsWith("Taxon: Quercus agrifolia"));
        assertThat(prepared.toDescribe()).as("its text is written in the background")
                .contains(PlantSpeciesName.of("quercus-agrifolia"));
        assertThat(violations("prepare.growthHabitNamed", Level.WARN)).isZero();
        assertThat(violations("prepare.lifeCycleNamed", Level.WARN)).isZero();
    }

    @Test
    void prepare_newSpeciesWithoutLifeCycle_cutsToGenus() {
        PlantIdentificationReceiver receiver = receiver("SHRUB", null);

        PlantCatalogIdentification prepared = receiver.prepare(placed(
                proposing(modelLineage(), Map.of("plant", "{\"growthHabit\":\"TREE\"}")),
                oakPlacement("47119566")), null);

        PlantGenusName quercus = PlantGenusName.of("quercus");
        assertThat(prepared.newSpecies()).isNull();
        assertThat(prepared.newGenus().name()).isEqualTo(quercus);
        assertThat(prepared.newGenus().description()).as("the genus holds the placeholder")
                .isEqualTo(Description.PLACEHOLDER);
        assertThat(prepared.toDescribe()).as("the cut genus is now the identified rank and still undescribed")
                .contains(quercus);
        assertThat(prepared.identified()).isEqualTo(quercus);
        assertThat(model().userPrompts()).as("the species' own call ran once").filteredOn(p -> p.startsWith("Taxon: Quercus agri"))
                .hasSize(1);
        assertThat(violations("prepare.lifeCycleNamed", Level.WARN)).isEqualTo(1.0);
        assertThat(violations("prepare.growthHabitNamed", Level.WARN)).isZero();
    }

    @Test
    void prepare_growthHabitNotAConstant_counted_thenTakenFromTheDescriptionCall() {
        PlantIdentificationReceiver receiver = receiver("TREE", "ANNUAL");

        PlantCatalogIdentification prepared = receiver.prepare(placed(
                proposing(modelLineage(), Map.of("plant", "{\"growthHabit\":\"BUSH\",\"lifeCycle\":\"PERENNIAL\"}")),
                oakPlacement("47119566")), null);

        assertThat(prepared.newSpecies().growthHabit()).isEqualTo(GrowthHabit.TREE);
        assertThat(prepared.newSpecies().lifeCycle()).as("the model's own, kept").isEqualTo(LifeCycle.PERENNIAL);
        assertThat(violations("prepare.growthHabit", Level.WARN)).isEqualTo(1.0);
    }

    // ----- the new order's clade -----

    @Test
    void prepare_newOrderWithoutPlacement_plantaeFloor_countedAtInfo() {
        PlantIdentificationReceiver receiver = receiver(null, null);

        PlantCatalogIdentification prepared = receiver.prepare(placed(oakOrder(), null), null);

        assertThat(prepared.newOrder().placedIn()).isEqualTo(CladeName.of("plantae"));
        assertThat(prepared.newOrder().description()).isEqualTo(Description.PLACEHOLDER);
        assertThat(violations("prepare.lineagePlaced", Level.INFO)).isEqualTo(1.0);
    }

    @Test
    void prepare_newOrderWhoseCladesStopAbovePlantae_plantaeFloor_countedAtWarn() {
        PlantIdentificationReceiver receiver = receiver(null, null);
        List<EolTaxon> taxa = new ArrayList<EolTaxon>(List.of(
                taxon(1, "Life", null, null),
                taxon(2, "Eukaryota", null, "2908256"),
                taxon(3, "Archaeplastida", "kingdom", "999999999"),
                taxon(20, "Fagales", "order", "4072")));

        PlantCatalogIdentification prepared = receiver.prepare(placed(oakOrder(), placement(taxa)), null);

        assertThat(prepared.newOrder().placedIn()).as("never Eukaryota").isEqualTo(CladeName.of("plantae"));
        assertThat(violations("prepare.plantaeOnLineage", Level.WARN)).isEqualTo(1.0);
    }

    // ----- citations -----

    @Test
    void pageCitation_isTheCitationTheIdentificationPathWrites() {
        PlantIdentificationReceiver receiver = receiver(null, null);
        EolPlacement oak = oakPlacement(null);
        PlantCatalogIdentification prepared = receiver.prepare(
                placed(proposing(modelLineage(), Map.of("plant", BOTH_FIELDS)), oak), null);

        OnlineSource cited = receiver.pageCitation(
                new EntityRef(new PlantsDomain(), PlantSpeciesName.of("quercus-agrifolia")), oak);

        assertThat(cited.name()).isEqualTo(CitationName.of("eol-quercus-agrifolia-1151806"));
        assertThat(prepared.citations()).extracting(RankCitation::source)
                .as("the identification path prepares the same citation").contains(cited);
    }

    @Test
    void prepare_stepWithoutPageId_noCitation_counted() {
        PlantIdentificationReceiver receiver = receiver(null, null);

        PlantCatalogIdentification prepared = receiver.prepare(
                placed(proposing(modelLineage(), Map.of("plant", BOTH_FIELDS)), oakPlacement(null)), null);

        assertThat(prepared.citations()).extracting(citation -> citation.source().name())
                .containsExactly(CitationName.of("eol-fagales-4072"), CitationName.of("eol-fagaceae-4197"),
                        CitationName.of("eol-quercus-agrifolia-1151806"));
        assertThat(violations("pageCitations.noPageId", Level.INFO)).as("the genus step has no page id")
                .isEqualTo(1.0);
    }

    @Test
    void commit_placedAnswer_returnsItsCitations_andWritesNone() {
        PlantIdentificationReceiver receiver = receiver(null, null);

        Catalogued kept = receiver.commit(receiver.prepare(placed(
                proposing(modelLineage(), Map.of("plant", BOTH_FIELDS)), oakPlacement("47119566")), null));

        assertThat(kept.citations()).extracting(RankCitation::rank).as("each new rank, top-down")
                .containsExactly(new EntityRef(new PlantsDomain(), PlantOrderName.of("fagales")),
                        new EntityRef(new PlantsDomain(), PlantFamilyName.of("fagaceae")),
                        new EntityRef(new PlantsDomain(), PlantGenusName.of("quercus")),
                        new EntityRef(new PlantsDomain(), PlantSpeciesName.of("quercus-agrifolia")));
        assertThat(kept.citations()).allSatisfy(citation -> {
            assertThat(citation.note()).isEqualTo("Placed by the Encyclopedia of Life");
            assertThat(nte.get(CitationAssociationQuery.class).findBySubject(citation.rank()).stream().toList())
                    .as("the receiver writes none of them").isEmpty();
        });
    }

    @Test
    void prepare_notPlacedByEol_citesNothing() {
        PlantIdentificationReceiver receiver = receiver(null, null);

        PlantCatalogIdentification prepared = receiver.prepare(
                placed(proposing(modelLineage(), Map.of("plant", BOTH_FIELDS)), null), null);

        assertThat(prepared.newSpecies()).as("new ranks, with no EOL page to cite").isNotNull();
        assertThat(prepared.citations()).isEmpty();
    }

    // ----- the rank source -----

    @Test
    void prepare_whenTheRankSourceFails_describesTheSpeciesFromItsLineageAndNotesTheFailure() {
        EolRankSource failing = pages -> {
            throw new IllegalStateException("EOL is down");
        };
        writing("TREE", "PERENNIAL");
        PlantIdentificationReceiver receiver = receiverReading(failing);

        receiver.prepare(placed(proposing(modelLineage(), Map.of()), oakPlacement("1151806", "47119566")), null);

        assertThat(model().userPrompts()).as("the species' own call is described from its lineage")
                .singleElement().satisfies(prompt -> assertThat(prompt)
                .contains("Lineage in the Encyclopedia of Life, root first: "));
        assertThat(violations("factsOf.factsLookup", Level.ERROR)).as("the failure is noticed once").isEqualTo(1.0);
    }

    @Test
    void prepare_withTheFieldsNamed_readsNoFacts() {
        List<String> reads = new ArrayList<String>();
        EolRankSource counting = pages -> {
            reads.add("read");
            return RankFactsCollection.empty();
        };
        writing(null, null);
        PlantIdentificationReceiver receiver = receiverReading(counting);

        receiver.prepare(placed(proposing(modelLineage(), Map.of("plant", BOTH_FIELDS)), oakPlacement("1151806", "47119566")), null);

        assertThat(reads).as("no required-field call, so no EOL facts").isEmpty();
    }

    // ----- an EOL page a naturalist named -----

    @Test
    void catalogued_returnsHeldRank() {
        PlantIdentificationReceiver receiver = receiver(null, null);
        List<EolTaxon> rosales = new ArrayList<EolTaxon>(rosidTaxa());
        rosales.add(taxon(20, "Rosales", "order", "4385"));

        assertThat(receiver.catalogued(placement(rosales)))
                .contains(new EntityRef(new PlantsDomain(), PlantOrderName.of("rosales")));
        assertThat(receiver.catalogued(oakPlacement("47119566"))).as("the coast live oak is not catalogued").isEmpty();
    }

    @Test
    void pageSpecies_takesHabitAndCycleFromOneCall() {
        List<PlantRanksToDescribe> requested = new ArrayList<PlantRanksToDescribe>();
        nte.get(DomainEvents.class).onRequest(PlantRanksToDescribe.class, requested::add);
        PlantIdentificationReceiver receiver = receiver("TREE", "PERENNIAL");
        PlantSpeciesName species = PlantSpeciesName.of("quercus-agrifolia");
        CitationAssociationQuery associations = nte.get(CitationAssociationQuery.class);

        PlantCatalogIdentification prepared = receiver.prepare(byPat(oakPlacement("47119566")), NO_CHARGE);

        assertThat(model().userPrompts()).as("one text-generation call, for the species").singleElement()
                .satisfies(prompt -> assertThat(prompt).startsWith("Taxon: Quercus agrifolia"));
        assertThat(prepared.identified()).isEqualTo(species);
        assertThat(prepared.newSpecies().description().preschool()).isEqualTo(TextGenerationServiceMock.written("Quercus agrifolia", "descriptionPreschool"));
        assertThat(prepared.newSpecies().growthHabit()).isEqualTo(GrowthHabit.TREE);
        assertThat(prepared.newSpecies().lifeCycle()).isEqualTo(LifeCycle.PERENNIAL);
        assertThat(prepared.newSpecies().commonNames()).isEmpty();
        assertThat(prepared.newOrder().placedIn()).isEqualTo(CladeName.of("rosids"));
        assertThat(prepared.newOrder().description()).isEqualTo(Description.PLACEHOLDER);
        assertThat(prepared.newGenus().description()).isEqualTo(Description.PLACEHOLDER);
        assertThat(prepared.newGenus().commonNames()).isEmpty();
        assertThat(prepared.toDescribe()).as("the new parents, never the identified species")
                .containsExactlyInAnyOrder(PlantOrderName.of("fagales"), PlantFamilyName.of("fagaceae"),
                        PlantGenusName.of("quercus"));
        assertThat(associations.findBySubject(new EntityRef(new PlantsDomain(), species)).stream().toList())
                .as("nothing is cited before the write").isEmpty();

        Catalogued kept = receiver.commit(prepared);

        assertThat(kept.landed()).isEqualTo(new EntityRef(new PlantsDomain(), species));
        assertThat(query.species().getByName(species).orElseThrow().description().preschool())
                .isEqualTo(TextGenerationServiceMock.written("Quercus agrifolia", "descriptionPreschool"));
        assertThat(requested).singleElement().satisfies(event -> assertThat(event.ranks())
                .containsExactlyInAnyOrder(PlantOrderName.of("fagales"), PlantFamilyName.of("fagaceae"),
                        PlantGenusName.of("quercus")));
        assertThat(kept.citations()).as("page 1151806 has TraitBank facts").isNotEmpty().allSatisfy(citation -> {
            assertThat(citation.rank()).isEqualTo(new EntityRef(new PlantsDomain(), species));
            assertThat(citation.note()).isEqualTo(PlantRankDescriber.FACT_NOTE);
        });
        assertThat(kept.citations()).extracting(citation -> citation.source().name())
                .as("no vision citation of a new rank's page: there was no vision identification")
                .doesNotContain(CitationName.of("eol-fagales-4072"));
        assertThat(associations.findBySubject(new EntityRef(new PlantsDomain(), species)).stream().toList())
                .as("the receiver writes none of them").isEmpty();
    }

    @Test
    void pageSpecies_aFactCitationThatBreaksItsRules_isLeftOut_andTheRankIsSaved() {
        EolPageId page = EolPageId.of("1151806");
        OnlineSource untitled = factCitation("eol-fact-untitled", "");
        OnlineSource valid = factCitation("eol-fact-valid", "A valid fact");
        writing("TREE", "PERENNIAL");
        PlantIdentificationReceiver receiver = receiverReading(pages -> RankFactsCollection.of(List.of(
                new EolRankFacts(page, "Quercus agrifolia grows in woodland.", List.of(untitled, valid)))));

        Catalogued kept = receiver.commit(receiver.prepare(byPat(oakPlacement("47119566")), NO_CHARGE));

        assertThat(kept.citations()).extracting(RankCitation::source).containsExactly(valid);
        assertThat(query.species().getByName(PlantSpeciesName.of("quercus-agrifolia"))).isPresent();
        assertThat(violations("validCitations.citation.source.title", Level.WARN)).isEqualTo(1.0);
    }

    private static OnlineSource factCitation(String name, String title) {
        return Eol.citation(CitationName.of(name), EolPageId.of("1151806"), title, null, null, null);
    }

    @Test
    void pageSpecies_withoutHabit_refused() {
        PlantIdentificationReceiver receiver = receiver(null, "PERENNIAL");

        assertThatThrownBy(() -> receiver.prepare(byPat(oakPlacement("47119566")), NO_CHARGE))
                .isInstanceOf(InvariantViolationException.class);
        assertThat(model().userPrompts()).hasSize(1);
        assertThat(violations("prepare.growthHabitNamed", Level.ERROR)).isEqualTo(1.0);
        assertThat(query.genera().getByName(PlantGenusName.of("quercus"))).as("nothing is cut to the genus").isEmpty();
    }

    @Test
    void pageGenus_underCataloguedFamily_createsOnlyGenus() {
        PlantIdentificationReceiver receiver = receiver(null, null);
        nte.get(PlantCommand.class).orders().insert(new PlantOrder(PlantOrderName.of("fagales"),
                TaxonomicOrder.of("Fagales"), WRITTEN, Set.of(), CladeName.of("rosids"), null));
        nte.get(PlantCommand.class).families().insert(new PlantFamily(PlantFamilyName.of("fagaceae"),
                PlantOrderName.of("fagales"), TaxonomicFamily.of("Fagaceae"), WRITTEN, Set.of(), null));
        List<EolTaxon> taxa = new ArrayList<EolTaxon>(rosidTaxa());
        taxa.add(taxon(20, "Fagales", "order", "4072"));
        taxa.add(taxon(21, "Fagaceae", "family", "4197"));
        taxa.add(taxon(22, "Quercus", "genus", "47119566"));

        PlantCatalogIdentification prepared = receiver.prepare(byPat(placement(taxa)), NO_CHARGE);

        PlantGenusName quercus = PlantGenusName.of("quercus");
        assertThat(prepared.newOrder()).isNull();
        assertThat(prepared.newFamily()).isNull();
        assertThat(prepared.newSpecies()).isNull();
        assertThat(prepared.newGenus().name()).isEqualTo(quercus);
        assertThat(prepared.newGenus().familyName()).isEqualTo(PlantFamilyName.of("fagaceae"));
        assertThat(prepared.newGenus().description().preschool()).isEqualTo(TextGenerationServiceMock.written("Quercus", "descriptionPreschool"));
        assertThat(prepared.newGenus().eolPage()).as("the page the naturalist named").isEqualTo(EolPageId.of("47119566"));
        assertThat(prepared.newGenus().commonNames()).isEmpty();
        assertThat(prepared.identified()).isEqualTo(quercus);
        assertThat(prepared.toDescribe()).as("the catalogued parents are described; the genus is never queued")
                .isEmpty();
        assertThat(model().userPrompts()).singleElement().satisfies(prompt -> assertThat(prompt).startsWith("Taxon: Quercus"));
        assertThat(receiver.commit(prepared).landed()).isEqualTo(new EntityRef(new PlantsDomain(), quercus));
        assertThat(query.genera().getByName(quercus)).isPresent();
    }

    // ----- the caller's budget: run once, immediately before the one description call -----

    @Test
    void pagePrepare_runsBeforeModelCallOnce_beforeTheDescriptionCall() {
        List<Integer> modelCallsAtCharge = new ArrayList<Integer>();
        PlantIdentificationReceiver receiver = receiver("TREE", "PERENNIAL");

        receiver.prepare(byPat(oakPlacement("47119566")), () -> modelCallsAtCharge.add(model().receivedCalls().size()));

        assertThat(modelCallsAtCharge).as("charged once, before the model is called").containsExactly(0);
        assertThat(model().receivedCalls()).hasSize(1);
    }

    @Test
    void pageRefusedOnItsData_neverRunsBeforeModelCall() {
        PlantIdentificationReceiver receiver = receiver("TREE", "PERENNIAL");
        List<String> charges = new ArrayList<String>();
        List<EolTaxon> taxa = new ArrayList<EolTaxon>(rosidTaxa());
        taxa.add(taxon(20, "Fagales", "order", "4072"));
        taxa.add(taxon(21, "Fagaceae", "family", "4197"));
        taxa.add(taxon(22, "Quercus", "genus", "47119566"));
        taxa.add(taxon(23, "Lithocarpus densiflorus", "species", "1151806"));

        assertThatThrownBy(() -> receiver.prepare(byPat(placement(taxa)), () -> charges.add("charge")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("binomialStartsWithGenus");

        assertThat(charges).as("nothing charged").isEmpty();
        assertThat(model().userPrompts()).isEmpty();
    }

    @Test
    void budgetRefusal_makesNoTextGenerationCall() {
        PlantIdentificationReceiver receiver = receiver("TREE", "PERENNIAL");
        IllegalStateException overBudget = new IllegalStateException("over budget");

        assertThatThrownBy(() -> receiver.prepare(byPat(oakPlacement("47119566")), () -> {
            throw overBudget;
        })).isSameAs(overBudget);

        assertThat(model().userPrompts()).isEmpty();
    }

    // ----- a name built from EOL's canonical name is observed before it is read (J4) -----

    /** The oak with its species spelled with an accented letter, which slugs to no catalogue name. */
    private static EolPlacement accentedOak() {
        List<EolTaxon> taxa = new ArrayList<EolTaxon>(rosidTaxa());
        taxa.add(taxon(20, "Fagales", "order", "4072"));
        taxa.add(taxon(21, "Fagaceae", "family", "4197"));
        taxa.add(taxon(22, "Quercus", "genus", "47119566"));
        taxa.add(taxon(23, "Quercus agr\u00effolia", "species", "1151806"));
        return placement(taxa);
    }

    @Test
    void catalogued_aNameTheCatalogueCannotSlug_isRefusedUnderTheReceiver() {
        PlantIdentificationReceiver receiver = receiver(null, null);

        assertThatThrownBy(() -> receiver.catalogued(accentedOak()))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageName");

        assertThat(violations("catalogued.pageName", Level.ERROR)).isEqualTo(1.0);
    }

    @Test
    void prepare_aPlacedNameTheCatalogueCannotSlug_isRefusedBeforeAnyRead() {
        PlantIdentificationReceiver receiver = receiver(null, null);

        assertThatThrownBy(() -> receiver.prepare(placed(
                proposing(modelLineage(), Map.of("plant", BOTH_FIELDS)), accentedOak()), null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageName");

        assertThat(violations("prepare.pageName", Level.ERROR)).isEqualTo(1.0);
        assertThat(model().userPrompts()).isEmpty();
    }

    @Test
    void pagePrepare_aNameTheCatalogueCannotSlug_isRefusedBeforeTheModelCall() {
        PlantIdentificationReceiver receiver = receiver("TREE", "PERENNIAL");
        List<String> charges = new ArrayList<String>();

        assertThatThrownBy(() -> receiver.prepare(byPat(accentedOak()), () -> charges.add("charge")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageName");

        assertThat(charges).as("nothing charged").isEmpty();
        assertThat(model().userPrompts()).isEmpty();
        assertThat(violations("prepare.pageName", Level.ERROR)).isEqualTo(1.0);
    }

    // ----- one name for the identified rank: catalogued finds what prepare created -----

    @Test
    void catalogued_findsTheSpeciesAPageCreated_evenWhenItsCanonicalNameCarriesASubgenus() {
        PlantIdentificationReceiver receiver = receiver("TREE", "PERENNIAL");
        EolPlacement oak = oakPlacement("47119566");
        // EOL spells some species with their subgenus; the catalogue names a species by genus and epithet
        EolPlacement subgenus = new EolPlacement(taxon(23, "Quercus (Quercus) agrifolia", "species", "1151806"),
                oak.lineage(), List.of(), oak.release());

        EntityRef landed = receiver.commit(receiver.prepare(byPat(subgenus), NO_CHARGE)).landed();

        assertThat(landed).isEqualTo(new EntityRef(new PlantsDomain(), PlantSpeciesName.of("quercus-agrifolia")));
        assertThat(receiver.catalogued(subgenus)).contains(landed);
    }

    // ----- the catalogue write -----

    @Test
    void commit_returnsSpeciesEntityRef() {
        PlantIdentificationReceiver receiver = receiver(null, null);
        PlantCatalogIdentification prepared = receiver.prepare(placed(
                proposing(modelLineage(), Map.of("plant", BOTH_FIELDS)), oakPlacement("47119566")), null);

        EntityRef landing = receiver.commit(prepared).landed();

        PlantSpeciesName species = PlantSpeciesName.of("quercus-agrifolia");
        assertThat(landing).isEqualTo(new EntityRef(new PlantsDomain(), species));
        assertThat(query.orders().getByName(PlantOrderName.of("fagales"))).isPresent();
        assertThat(query.families().getByName(PlantFamilyName.of("fagaceae"))).isPresent();
        assertThat(query.genera().getByName(PlantGenusName.of("quercus"))).isPresent();
        assertThat(query.species().getByName(species)).isPresent();
        assertThat(query.images().forParentName(species).stream().toList()).as("no photo is written").isEmpty();
    }

    @Test
    void prepare_newOrderFamilyGenusSpecies_repeatsNoSelectUnderTheArmedGate() {
        // every rank is new and cited; the armed select gate fails the test on any repeated select
        PlantIdentificationReceiver receiver = receiver("TREE", "PERENNIAL");

        EntityRef landing = receiver.commit(receiver.prepare(placed(proposing(modelLineage(), Map.of()),
                oakPlacement("47119566")), null)).landed();

        assertThat(landing.name()).isEqualTo(PlantSpeciesName.of("quercus-agrifolia"));
        assertThat(query.species().getByName(PlantSpeciesName.of("quercus-agrifolia")).orElseThrow().lifeCycle())
                .isEqualTo(LifeCycle.PERENNIAL);
    }

    // ----- the background description -----

    @Test
    void newRanks_areSavedAsPlaceholders_andRequestedOnce() {
        List<PlantRanksToDescribe> requested = new ArrayList<PlantRanksToDescribe>();
        nte.get(DomainEvents.class).onRequest(PlantRanksToDescribe.class, requested::add);
        PlantIdentificationReceiver receiver = receiver(null, null);

        receiver.commit(receiver.prepare(placed(proposing(modelLineage(), Map.of("plant", BOTH_FIELDS)),
                oakPlacement("47119566")), null));

        assertThat(requested).singleElement().satisfies(event -> assertThat(event.ranks())
                .containsExactlyInAnyOrder(PlantOrderName.of("fagales"), PlantFamilyName.of("fagaceae"),
                        PlantGenusName.of("quercus"), PlantSpeciesName.of("quercus-agrifolia")));
        assertThat(query.orders().getByName(PlantOrderName.of("fagales")).orElseThrow().description())
                .isEqualTo(Description.PLACEHOLDER);
        assertThat(query.genera().getByName(PlantGenusName.of("quercus")).orElseThrow().description())
                .isEqualTo(Description.PLACEHOLDER);
        assertThat(query.species().getByName(PlantSpeciesName.of("quercus-agrifolia")).orElseThrow().description())
                .as("the identified rank too").isEqualTo(Description.PLACEHOLDER);
    }

    @Test
    void newSpecies_underDescribedParents_isTheOnlyRankRequested() {
        List<PlantRanksToDescribe> requested = new ArrayList<PlantRanksToDescribe>();
        nte.get(DomainEvents.class).onRequest(PlantRanksToDescribe.class, requested::add);
        PlantIdentificationReceiver receiver = receiver(null, null);
        EolProposedLineage thyme = new EolProposedLineage("Plantae", "Magnoliopsida", "Lamiales", "Lamiaceae",
                "Thymus", "Thymus testensis");

        receiver.commit(receiver.prepare(placed(proposing(thyme, Map.of("plant", BOTH_FIELDS)), null), null));

        assertThat(requested).singleElement().satisfies(event -> assertThat(event.ranks())
                .containsExactly(PlantSpeciesName.of("thymus-testensis")));
    }

    @Test
    void cataloguedPlaceholderParent_isQueued_withTheNewRanks() {
        PlantIdentificationReceiver receiver = receiver(null, null);
        PlantFamily lamiaceae = query.families().getByName(PlantFamilyName.of("lamiaceae")).orElseThrow();
        nte.get(PlantCommand.class).families().update(lamiaceae.withDescription(Description.PLACEHOLDER));
        List<PlantRanksToDescribe> requested = new ArrayList<PlantRanksToDescribe>();
        nte.get(DomainEvents.class).onRequest(PlantRanksToDescribe.class, requested::add);
        EolProposedLineage thyme = new EolProposedLineage("Plantae", "Magnoliopsida", "Lamiales", "Lamiaceae",
                "Thymus", "Thymus testensis");

        receiver.commit(receiver.prepare(placed(proposing(thyme, Map.of("plant", BOTH_FIELDS)), null), null));

        assertThat(requested).singleElement().satisfies(event -> assertThat(event.ranks())
                .containsExactlyInAnyOrder(PlantFamilyName.of("lamiaceae"), PlantSpeciesName.of("thymus-testensis")));
    }

    @Test
    void aSpeciesWithoutGrowthHabit_takesOnlyTheFieldFromItsCall_andIsQueued() {
        List<PlantRanksToDescribe> requested = new ArrayList<PlantRanksToDescribe>();
        nte.get(DomainEvents.class).onRequest(PlantRanksToDescribe.class, requested::add);
        PlantIdentificationReceiver receiver = receiver("TREE", null);

        receiver.commit(receiver.prepare(placed(proposing(modelLineage(), Map.of("plant", "{\"lifeCycle\":\"PERENNIAL\"}")),
                oakPlacement("47119566")), null));

        assertThat(model().userPrompts()).singleElement().satisfies(prompt -> assertThat(prompt).startsWith("Taxon: Quercus agrifolia"));
        assertThat(requested).singleElement().satisfies(event -> assertThat(event.ranks())
                .containsExactlyInAnyOrder(PlantOrderName.of("fagales"), PlantFamilyName.of("fagaceae"),
                        PlantGenusName.of("quercus"), PlantSpeciesName.of("quercus-agrifolia")));
    }

    @Test
    void identifiedCataloguedPlaceholderRank_isQueued() {
        PlantIdentificationReceiver receiver = receiver(null, null);
        PlantFamily stored = query.families().getByName(PlantFamilyName.of("lamiaceae")).orElseThrow();
        nte.get(PlantCommand.class).families().update(stored.withDescription(Description.PLACEHOLDER));
        List<PlantRanksToDescribe> requested = new ArrayList<PlantRanksToDescribe>();
        nte.get(DomainEvents.class).onRequest(PlantRanksToDescribe.class, requested::add);
        ProposedAnswer proposed = proposing(new EolProposedLineage("Plantae", "Magnoliopsida", "Lamiales", "Lamiaceae", null, null), Map.of());
        ProposedAnswer family = new ProposedAnswer(proposed.lineage(), "FAMILY", proposed.commonName(),
                proposed.confidence(), proposed.evidence(), proposed.alternatives(), proposed.referenceUrl(), null, proposed.extrasJson());

        receiver.commit(receiver.prepare(placed(family, null), null));

        assertThat(requested).singleElement().satisfies(event -> assertThat(event.ranks())
                .containsExactly(PlantFamilyName.of("lamiaceae")));
    }

    // ----- fixtures -----

    /** The graph's language model: scripted before a call, read after it. */
    private TextGenerationServiceMock model() {
        return nte.get(TextGenerationServiceMock.class);
    }

    /** The graph's receiver, with a model that writes descriptions and the growth habit and life cycle when given. */
    private PlantIdentificationReceiver receiver(@Nullable String habit, @Nullable String cycle) {
        writing(habit, cycle);
        return nte.get(PlantIdentificationReceiver.class);
    }

    /** The graph's receiver, built by hand so that it reads EOL's facts from {@code rankSource}. */
    private PlantIdentificationReceiver receiverReading(EolRankSource rankSource) {
        return new PlantIdentificationReceiver(query, nte.get(TreeOfLifeQuery.class),
                nte.get(PlantCatalogIdentificationTransaction.class), rankSource, nte.get(DomainEvents.class),
                nte.get(RankDescriptionWriter.class));
    }

    private static List<String> constants(ReceiverExtras extras, String property) throws Exception {
        List<String> constants = new ArrayList<String>();
        new ObjectMapper().readTree(extras.schemaJson()).get(property).get("enum")
                .forEach(node -> constants.add(node.asText()));
        return constants;
    }

    /** The graph's model, writing the growth habit and life cycle given, and leaving out one that is null. */
    private TextGenerationServiceMock writing(@Nullable String habit, @Nullable String cycle) {
        fillOrLeaveOut("growthHabit", habit);
        fillOrLeaveOut("lifeCycle", cycle);
        return model().leaveOut("features");
    }

    private void fillOrLeaveOut(String field, @Nullable String value) {
        if (value == null) {
            model().leaveOut(field);
        } else {
            model().fill(field, value);
        }
    }

    /** Whatever a test asks of the model, it asks as a botanist and for both fields. */
    @AfterEach
    void everyCallAsksABotanistForBothFields() {
        assertThat(model().receivedCalls()).allSatisfy(call -> {
            assertThat(call.systemPrompt()).contains("expert botanist");
            assertThat(call.tool().parametersJson()).contains("growthHabit").contains("lifeCycle");
        });
    }

    private double violations(String methodAndName, Level level) {
        return meters.find(MeterNames.CHECK)
                .tag(MeterNames.NAME, "PlantIdentificationReceiver." + methodAndName)
                .tag(MeterNames.OUTCOME, MeterNames.VIOLATED)
                .tag(MeterNames.LEVEL, level.tagValue())
                .counters().stream()
                .mapToDouble(Counter::count)
                .sum();
    }

    /** The model's names for the coast live oak: the right chain, the wrong species. */
    private static EolProposedLineage modelLineage() {
        return new EolProposedLineage("Plantae", "Magnoliopsida", "Fagales", "Fagaceae", "Quercus",
                "Quercus wislizeni");
    }

    /** The model's names, right this time. */
    private static EolProposedLineage oakLineage() {
        return new EolProposedLineage("Plantae", "Magnoliopsida", "Fagales", "Fagaceae", "Quercus",
                "Quercus agrifolia");
    }

    /** An oak identified only to its order, which the catalogue does not hold. */
    private static ProposedAnswer oakOrder() {
        return new ProposedAnswer(new EolProposedLineage("Plantae", "Magnoliopsida", "Fagales", null, null, null),
                "ORDER", "Beech Order", 0.8, "Catkins and nuts in cups", List.of(), null, null, Map.of());
    }

    private static ProposedAnswer proposing(EolProposedLineage lineage, Map<String, String> extras) {
        return new ProposedAnswer(lineage, "SPECIES", "Coast Live Oak", 0.9,
                "Convex, spiny-edged evergreen leaves", List.of(), null, null, extras);
    }

    /** The caller's reservation, where a test does not watch it. */
    private static final Runnable NO_CHARGE = () -> {
    };

    private static PagePlacement byPat(EolPlacement placement) {
        return new PagePlacement(placement, NaturalistName.of("pat"));
    }

    private static PlacedAnswer placed(ProposedAnswer proposed, @Nullable EolPlacement placement) {
        return new PlacedAnswer(proposed, placement, NaturalistName.of("pat"), "the oak tree", null, null, null,
                Instant.parse("2026-12-15T10:00:00Z"));
    }

    /** EOL's lineage down to Rosids, each page id the one its clade bookmarks. */
    private static List<EolTaxon> rosidTaxa() {
        return List.of(
                taxon(1, "Life", null, null),
                taxon(2, "Eukaryota", null, "2908256"),
                taxon(3, "Archaeplastida", "kingdom", "42430800"),
                taxon(4, "Angiosperms", null, "282"),
                taxon(5, "Eudicots", null, "283"),
                taxon(6, "Superrosids", "superorder", "47107716"),
                taxon(7, "Rosids", null, "47107717"));
    }

    /** The coast live oak as EOL places it: Fagales, Fagaceae, Quercus. */
    private static EolPlacement oakPlacement(@Nullable String genusPage) {
        return oakPlacement("4072", genusPage);
    }

    /** The same oak, with Fagales on the given page (one the Dynamic Hierarchy seed holds, to have facts). */
    private static EolPlacement oakPlacement(String orderPage, @Nullable String genusPage) {
        List<EolTaxon> taxa = new ArrayList<EolTaxon>(rosidTaxa());
        taxa.add(taxon(20, "Fagales", "order", orderPage));
        taxa.add(taxon(21, "Fagaceae", "family", "4197"));
        taxa.add(taxon(22, "Quercus", "genus", genusPage));
        taxa.add(taxon(23, "Quercus agrifolia", "species", "1151806"));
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
