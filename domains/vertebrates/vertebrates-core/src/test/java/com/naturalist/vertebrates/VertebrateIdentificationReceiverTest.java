package com.naturalist.vertebrates;

import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.EolPageId;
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
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.test.context.Wired;
import com.naturalist.textgeneration.TextGenerationServiceMock;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.naturalist.test.observability.ObserverCount;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The vertebrates receiver: names from EOL's lineage (or the model's), the ranks new to the catalogue, a new order's
 * group, where a new order or snake family sits, and EOL's citations. The seed holds Squamata, Viperidae and Crotalus,
 * Phrynosomatidae and Sceloporus; the names beginning "Test" are made up, so they are new to it.
 */
class VertebrateIdentificationReceiverTest {

    private static final EolProvenance PROVENANCE = new EolProvenance("dh-3-2", "EOL", null);
    private static final NaturalistName NATURALIST = NaturalistName.of("test-naturalist");
    private static final Runnable NO_CHARGE = () -> {
    };

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    VertebrateQuery query;
    @Wired
    VertebrateIdentificationReceiver receiver;

    @Test
    void declaresItsDomainAnchorAndExpert_andAsksTheModelForNoFact() {
        assertThat(receiver.domain()).isEqualTo(new VertebratesDomain());
        assertThat(receiver.anchor()).isEqualTo("Reptilia");
        assertThat(receiver.anchorAliases()).containsExactlyInAnyOrder("Aves", "Reptilia", "Sauropsida");
        assertThat(receiver.expertWord()).isEqualTo("vertebrate zoologist");
        assertThat(receiver.extras()).isEmpty();
        assertThat(receiver.followUp(placed("SPECIES", lizardNames("Reptilia"), null))).isEmpty();
    }

    // ----- a photo -----

    @Test
    void aNewLizard_isSavedUnderTheRanksHeld_withNoFactOfItsOwn() {
        List<VertebrateRanksToDescribe> requested = requests();

        Catalogued kept = receiver.commit(receiver.prepare(placed("SPECIES", lizardNames("Reptilia"),
                lizard("Sceloporus testus")), null));

        VertebrateSpeciesName species = VertebrateSpeciesName.of("sceloporus-testus");
        assertThat(kept.landed()).isEqualTo(new EntityRef(new VertebratesDomain(), species));
        VertebrateSpecies saved = query.species().getByName(species).orElseThrow();
        assertThat(saved.genusName()).isEqualTo(VertebrateGenusName.of("sceloporus"));
        assertThat(saved.description()).as("no word of the reply is saved").isEqualTo(Description.PLACEHOLDER);
        assertThat(saved.commonNames()).isEmpty();
        assertThat(saved.eolPage()).isEqualTo(EolPageId.of("900000003"));
        assertThat(kept.citations()).extracting(citation -> citation.source().name())
                .containsExactly(CitationName.of("eol-sceloporus-testus-900000003"));
        assertThat(requested).singleElement().satisfies(request -> assertThat(request.ranks()).containsExactly(species));
        assertThat(factsOf(saved).venom()).as("nobody has said").isNull();
        assertThat(model().userPrompts()).as("a photo's hand-off calls no text model").isEmpty();
    }

    @Test
    void aNewSnakeFamily_isPlacedWithTheSnakes() {
        VertebrateCatalogIdentification prepared = receiver.prepare(placed("SPECIES", snakeNames(), snake()), null);

        assertThat(prepared.newOrder()).as("Squamata is catalogued").isNull();
        assertThat(prepared.newFamily().placedIn()).isEqualTo(CladeName.of("serpentes"));
        assertThat(prepared.identified()).isEqualTo(VertebrateSpeciesName.of("testophis-testus"));
        assertThat(prepared.toDescribe()).containsExactlyInAnyOrder(VertebrateFamilyName.of("testophidae"),
                VertebrateGenusName.of("testophis"), VertebrateSpeciesName.of("testophis-testus"));
    }

    @Test
    void aNewSquamateFamilyWithoutSerpentesAboveIt_isALizards() {
        List<EolTaxon> taxa = squamata();
        taxa.add(taxon(41, "Testosauridae", "family", "900000001"));

        VertebrateCatalogIdentification prepared = receiver.prepare(placed("FAMILY", snakeNames(), placement(taxa)), null);

        assertThat(prepared.newFamily().placedIn()).isEqualTo(CladeName.of("reptilia"));
    }

    @Test
    void aNewSquamateFamilyEolCouldNotPlace_isSaidToBeNeither() {
        VertebrateCatalogIdentification prepared = receiver.prepare(placed("SPECIES", snakeNames(), null), null);

        assertThat(prepared.newFamily().placedIn()).as("no page may call it a lizard on a guess").isNull();
        assertThat(levels("prepare.familyLineagePlaced")).containsExactly("info");
        assertThat(prepared.citations()).isEmpty();
    }

    @Test
    void aNewBird_getsItsGroupFromAves_andAnOrderWithoutAPageIsNotCited() {
        VertebrateCatalogIdentification prepared = receiver.prepare(placed("SPECIES", gannetNames("Aves"), gannet()), null);

        assertThat(prepared.newOrder().group()).as("Reptilia is on a bird's lineage too").isEqualTo(VertebrateGroup.BIRD);
        assertThat(prepared.newOrder().placedIn()).isEqualTo(CladeName.of("aves"));
        assertThat(prepared.newOrder().eolPage()).isNull();
        assertThat(prepared.newFamily().placedIn()).as("a bird family takes its order's place").isNull();
        assertThat(prepared.citations()).extracting(citation -> citation.source().name())
                .containsExactly(CitationName.of("eol-sulidae-7984"), CitationName.of("eol-morus-45509064"),
                        CitationName.of("eol-morus-testus-900000003"));
        assertThat(levels("rankCitations.noPageId")).containsExactly("info");
        assertThat(nte.counts().violations(RECEIVER + "prepare.groupOnLineage")).as("the tree answered it").isEmpty();
    }

    @Test
    void aNewReptileOrder_getsItsGroupAndClade() {
        List<EolTaxon> taxa = reptilia();
        taxa.add(taxon(21, "Testocrocodylia", "order", "900000001"));

        VertebrateCatalogIdentification prepared = receiver.prepare(placed("ORDER", snakeNames(), placement(taxa)), null);

        assertThat(prepared.newOrder().group()).isEqualTo(VertebrateGroup.REPTILE);
        assertThat(prepared.newOrder().placedIn()).isEqualTo(CladeName.of("reptilia"));
    }

    @Test
    void aNewOrderEolCouldNotPlace_takesItsGroupFromTheModelsClass() {
        assertThat(receiver.prepare(placed("SPECIES", gannetNames("Aves"), null), null).newOrder())
                .satisfies(order -> assertThat(order.group()).isEqualTo(VertebrateGroup.BIRD))
                .satisfies(order -> assertThat(order.placedIn()).isEqualTo(CladeName.of("aves")));
    }

    /** Sauropsida is birds and reptiles both. */
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"Sauropsida", "Mammalia"})
    void aNewOrderNobodyCanGroup_isRefused(@Nullable String modelClass) {
        assertThatThrownBy(() -> receiver.prepare(placed("SPECIES", gannetNames(modelClass), null), null))
                .isInstanceOfSatisfying(IdentificationRefused.class, refused ->
                        assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.UNPLACEABLE));

        assertThat(levels("prepare.groupNamed")).containsExactly("error");
    }

    /** The order is catalogued, and it says what it holds: the class the model gave does not matter. */
    @Test
    void aCataloguedOrder_needsNoClassFromTheModel() {
        VertebrateCatalogIdentification prepared = receiver.prepare(
                placed("SPECIES", lizardNames("Sauropsida"), null), null);

        assertThat(prepared.newOrder()).isNull();
        assertThat(prepared.newSpecies().name()).isEqualTo(VertebrateSpeciesName.of("sceloporus-testus"));
    }

    @Test
    void aLineageWithoutItsFamily_isCutToTheOrder_andTheModelsNameDoesNotFillTheGap() {
        List<EolTaxon> taxa = squamata();
        taxa.add(taxon(42, "Sceloporus", "genus", "19576"));

        VertebrateCatalogIdentification prepared = receiver.prepare(
                placed("GENUS", lizardNames("Reptilia"), placement(taxa)), null);

        assertThat(prepared.identified()).isEqualTo(VertebrateOrderName.of("squamata"));
        assertThat(levels("prepare.rungNamed.family")).containsExactly("info");
    }

    @Test
    void aLineageWithoutAnOrder_isRefusedAsUnplaceable() {
        List<EolTaxon> taxa = reptilia();
        taxa.add(taxon(41, "Testosauridae", "family", "900000001"));

        assertThatThrownBy(() -> receiver.prepare(placed("FAMILY", snakeNames(), placement(taxa)), null))
                .isInstanceOfSatisfying(IdentificationRefused.class, refused ->
                        assertThat(refused.reason()).isEqualTo(IdentificationRefused.Reason.UNPLACEABLE));
    }

    @Test
    void aCataloguedRankStillHoldingThePlaceholder_isAskedForAgain() {
        VertebrateFamilyName family = VertebrateFamilyName.of("phrynosomatidae");
        nte.get(VertebrateCommand.class).families().update(
                query.families().getByName(family).orElseThrow().withDescription(Description.PLACEHOLDER));

        VertebrateCatalogIdentification prepared = receiver.prepare(
                placed("SPECIES", lizardNames("Reptilia"), lizard("Sceloporus testus")), null);

        assertThat(prepared.toDescribe())
                .containsExactlyInAnyOrder(family, VertebrateSpeciesName.of("sceloporus-testus"));
    }

    // ----- an EOL page a naturalist named -----

    @Test
    void catalogued_findsTheRankHeld_andOnlyThat() {
        assertThat(receiver.catalogued(lizard("Sceloporus occidentalis"))).contains(new EntityRef(new VertebratesDomain(),
                VertebrateSpeciesName.of("sceloporus-occidentalis")));
        assertThat(receiver.catalogued(snake())).isEmpty();
    }

    @Test
    void aPage_isDescribedOnce_afterTheCharge_andItsNewParentsAreQueued() {
        List<Integer> callsAtCharge = new ArrayList<>();
        List<VertebrateRanksToDescribe> requested = requests();
        model().leaveOut("features");

        VertebrateCatalogIdentification prepared = receiver.prepare(new PagePlacement(snake(), NATURALIST),
                () -> callsAtCharge.add(model().receivedCalls().size()));
        receiver.commit(prepared);

        assertThat(callsAtCharge).containsExactly(0);
        assertThat(model().userPrompts()).singleElement().satisfies(prompt -> assertThat(prompt)
                .startsWith("Taxon: Testophis testus").contains(VertebrateRankDescriber.SAY_NOTHING_OF_DANGER));
        assertThat(query.species().getByName(VertebrateSpeciesName.of("testophis-testus")).orElseThrow()
                .description().preschool())
                .isEqualTo(TextGenerationServiceMock.written("Testophis testus", "descriptionPreschool"));
        assertThat(query.families().getByName(VertebrateFamilyName.of("testophidae")).orElseThrow().placedIn())
                .isEqualTo(CladeName.of("serpentes"));
        assertThat(requested).singleElement().satisfies(request -> assertThat(request.ranks()).containsExactlyInAnyOrder(
                VertebrateFamilyName.of("testophidae"), VertebrateGenusName.of("testophis")));
    }

    @Test
    void aPageWhoseLineageLacksItsGenus_isRefusedBeforeAnythingIsCharged() {
        List<EolTaxon> taxa = squamata();
        taxa.add(taxon(41, "Viperidae", "family", "8116"));
        taxa.add(taxon(43, "Crotalus testus", "species", "900000003"));
        List<String> charges = new ArrayList<>();

        assertThatThrownBy(() -> receiver.prepare(new PagePlacement(placement(taxa), NATURALIST), () -> charges.add("one")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageRankReached");

        assertThat(charges).isEmpty();
        assertThat(model().userPrompts()).isEmpty();
    }

    @Test
    void aBudgetRefusal_callsNoModel() {
        IllegalStateException overBudget = new IllegalStateException("over budget");

        assertThatThrownBy(() -> receiver.prepare(new PagePlacement(snake(), NATURALIST), () -> {
            throw overBudget;
        })).isSameAs(overBudget);

        assertThat(model().userPrompts()).isEmpty();
    }

    @Test
    void aNameTheCatalogueCannotSlug_isRefusedBeforeAnyRead() {
        assertThatThrownBy(() -> receiver.catalogued(lizard("Sceloporus t\u00e1stus")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageName");
    }

    @Test
    void pageCitation_isTheOneAnIdentificationWrites() {
        EolPlacement placement = lizard("Sceloporus testus");
        VertebrateCatalogIdentification prepared = receiver.prepare(
                placed("SPECIES", lizardNames("Reptilia"), placement), null);

        OnlineSource cited = receiver.pageCitation(new EntityRef(new VertebratesDomain(),
                VertebrateSpeciesName.of("sceloporus-testus")), placement);

        assertThat(prepared.citations()).extracting(RankCitation::source).containsExactly(cited);
    }

    // ----- fixtures -----

    private static final String RECEIVER = "VertebrateIdentificationReceiver.";

    private List<String> levels(String check) {
        return nte.counts().violations(RECEIVER + check).stream().map(ObserverCount::level).toList();
    }

    private List<VertebrateRanksToDescribe> requests() {
        List<VertebrateRanksToDescribe> requested = new ArrayList<>();
        nte.get(DomainEvents.class).onRequest(VertebrateRanksToDescribe.class, requested::add);
        return requested;
    }

    private TextGenerationServiceMock model() {
        return nte.get(TextGenerationServiceMock.class);
    }

    private static EolProposedLineage lizardNames(@Nullable String modelClass) {
        return new EolProposedLineage("Animalia", modelClass, "Squamata", "Phrynosomatidae", "Sceloporus",
                "Sceloporus testus");
    }

    private static EolProposedLineage snakeNames() {
        return new EolProposedLineage("Animalia", "Reptilia", "Squamata", "Testophidae", "Testophis", "Testophis testus");
    }

    private static EolProposedLineage gannetNames(@Nullable String modelClass) {
        return new EolProposedLineage("Animalia", modelClass, "Suliformes", "Sulidae", "Morus", "Morus testus");
    }

    private static PlacedAnswer placed(String rank, EolProposedLineage names, @Nullable EolPlacement placement) {
        ProposedAnswer proposed = new ProposedAnswer(names, rank, "A name the model gave", 0.9, "What it saw", List.of(),
                null, null, Map.of());
        return new PlacedAnswer(proposed, placement, NATURALIST, "the animal by the path", null, null, null,
                Instant.parse("2026-12-29T10:00:00Z"));
    }

    /** EOL's lineage down to Reptilia, with the page ids the clades bookmark. */
    private static List<EolTaxon> reptilia() {
        return new ArrayList<>(List.of(
                taxon(1, "Life", null, "2913056"),
                taxon(2, "Eukaryota", "domain", "2908256"),
                taxon(3, "Metazoa", "kingdom", "1"),
                taxon(4, "Chordata", "phylum", "694"),
                taxon(5, "Vertebrata", "subphylum", "2774383"),
                taxon(6, "Tetrapoda", null, "46557930"),
                taxon(7, "Reptilia", null, "1703")));
    }

    private static List<EolTaxon> squamata() {
        List<EolTaxon> taxa = reptilia();
        taxa.add(taxon(20, "Squamata", "order", "1704"));
        return taxa;
    }

    private static EolPlacement lizard(String species) {
        List<EolTaxon> taxa = squamata();
        taxa.add(taxon(41, "Phrynosomatidae", "family", "8105"));
        taxa.add(taxon(42, "Sceloporus", "genus", "19576"));
        taxa.add(taxon(43, species, "species", "900000003"));
        return placement(taxa);
    }

    private static EolPlacement snake() {
        List<EolTaxon> taxa = squamata();
        taxa.add(taxon(30, "Serpentes", "suborder", "46559499"));
        taxa.add(taxon(41, "Testophidae", "family", "900000001"));
        taxa.add(taxon(42, "Testophis", "genus", "900000002"));
        taxa.add(taxon(43, "Testophis testus", "species", "900000003"));
        return placement(taxa);
    }

    private static EolPlacement gannet() {
        List<EolTaxon> taxa = reptilia();
        taxa.add(taxon(10, "Dinosauria", null, "3014672"));
        taxa.add(taxon(11, "Aves", "class", "695"));
        taxa.add(taxon(20, "Suliformes", "order", null));
        taxa.add(taxon(41, "Sulidae", "family", "7984"));
        taxa.add(taxon(42, "Morus", "genus", "45509064"));
        taxa.add(taxon(43, "Morus testus", "species", "900000003"));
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

    /** What a rank page would show of a species kept under the squamates. */
    private VertebrateFacts factsOf(VertebrateSpecies species) {
        VertebrateGenus genus = query.genera().getByName(species.genusName()).orElseThrow();
        VertebrateFamily family = query.families().getByName(genus.familyName()).orElseThrow();
        VertebrateOrder order = query.orders().getByName(family.orderName()).orElseThrow();
        return query.factsOf(order, List.of(species.name(), genus.name(), family.name(), order.name()));
    }
}
