package com.naturalist.vertebrates;

import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.Eol;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.EolRankEntityCollections.RankFactsCollection;
import com.naturalist.authority.eol.EolRankFacts;
import com.naturalist.authority.eol.EolRankSource;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.catalog.EntityRef;
import com.naturalist.clades.CladeName;
import com.naturalist.taxonomy.TaxonomicOrder;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.library.CitationAssociation;
import com.naturalist.library.CitationAssociationQuery;
import com.naturalist.library.LibraryCommand;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;
import com.naturalist.textgeneration.TextGenerationServiceMock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Ranks whose description is still the placeholder are described together in the background; only a real
 * description, written from EOL's facts for the rank's page, is kept.
 */
class VertebrateDescriptionCommandImplTest {

    /** Squamata is in the vertebrates seed and in EOL's test hierarchy. */
    private static final VertebrateOrderName SQUAMATA = VertebrateOrderName.of("squamata");

    /** In the vertebrates seed. */
    private static final VertebrateFamilyName VIPERIDAE = VertebrateFamilyName.of("viperidae");

    private static final VertebrateGenusName CROTALUS = VertebrateGenusName.of("crotalus");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    /** The graph's language model: scripted before a call, read after it. */
    private TextGenerationServiceMock model() {
        return nte.get(TextGenerationServiceMock.class);
    }

    /** The graph's command, over a model that writes (or is unavailable). */
    private VertebrateCommand.DescriptionCommand command(boolean modelWorks) {
        if (!modelWorks) {
            model().unavailable();
        }
        return nte.get(VertebrateCommand.DescriptionCommand.class);
    }

    private void storeOrderDescription(Description description) {
        VertebrateOrder order = nte.get(VertebrateQuery.class).orders().getByName(SQUAMATA).orElseThrow();
        nte.get(VertebrateCommand.class).orders().update(order.withDescription(description));
    }

    private Description storedOrderDescription() {
        return nte.get(VertebrateQuery.class).orders().getByName(SQUAMATA).orElseThrow().description();
    }

    @Test
    void describe_writesAPlaceholderRank_fromEolsPage() {
        VertebrateCommand.DescriptionCommand command = command(true);
        storeOrderDescription(Description.PLACEHOLDER);

        command.describe(Set.of(SQUAMATA));

        assertThat(storedOrderDescription().preschool()).isEqualTo(TextGenerationServiceMock.written("Squamata", "descriptionPreschool"));
        assertThat(model().userPrompts()).singleElement().satisfies(call -> assertThat(call).startsWith("Taxon: Squamata"));
    }

    @Test
    void describe_writesThePagePlacementPutsTheRankOn() {
        VertebrateCommand.DescriptionCommand command = command(true);
        VertebrateOrder order = nte.get(VertebrateQuery.class).orders().getByName(SQUAMATA).orElseThrow();
        nte.get(VertebrateCommand.class).orders().update(order.withDescription(Description.PLACEHOLDER)
                .withEolPage(null));

        command.describe(Set.of(SQUAMATA));

        assertThat(nte.get(VertebrateQuery.class).orders().getByName(SQUAMATA).orElseThrow().eolPage())
                .isEqualTo(EolPageId.of("1704"));
    }

    @Test
    void describe_aPageAnotherRankHolds_isCountedAndLeftOff_andTheDescriptionStillLands() {
        VertebrateCommand.DescriptionCommand command = command(true);
        VertebrateOrder order = nte.get(VertebrateQuery.class).orders().getByName(SQUAMATA).orElseThrow();
        nte.get(VertebrateCommand.class).orders().update(order.withDescription(Description.PLACEHOLDER)
                .withEolPage(null));
        VertebrateFamily family = nte.get(VertebrateQuery.class).families().getByName(VIPERIDAE).orElseThrow();
        nte.get(VertebrateCommand.class).families().update(family.withEolPage(EolPageId.of("1704")));

        command.describe(Set.of(SQUAMATA));

        VertebrateOrder stored = nte.get(VertebrateQuery.class).orders().getByName(SQUAMATA).orElseThrow();
        assertThat(stored.description().preschool()).isNotEqualTo(Description.PLACEHOLDER.preschool());
        assertThat(stored.eolPage()).isNull();
        assertThat(nte.counts().violations("VertebrateDescriptionCommandImpl.describe.pageHeldByAnotherRank")).hasSize(1);
    }

    @Test
    void describe_ranksOfSeveralKinds_areReadPerKind_andOnlyThoseEolPlacesAreWritten() {
        VertebrateCommand.DescriptionCommand command = command(true);
        storeOrderDescription(Description.PLACEHOLDER);
        VertebrateFamily family = nte.get(VertebrateQuery.class).families().getByName(VIPERIDAE).orElseThrow();
        nte.get(VertebrateCommand.class).families().update(family.withDescription(Description.PLACEHOLDER));
        VertebrateGenus genus = nte.get(VertebrateQuery.class).genera().getByName(CROTALUS).orElseThrow();
        nte.get(VertebrateCommand.class).genera().update(genus.withDescription(Description.PLACEHOLDER));

        command.describe(Set.of(SQUAMATA, VIPERIDAE, CROTALUS));

        assertThat(storedOrderDescription().preschool()).isEqualTo(TextGenerationServiceMock.written("Squamata", "descriptionPreschool"));
        assertThat(model().userPrompts()).as("EOL's test hierarchy places the order alone, and nothing below it").hasSize(1);
        assertThat(nte.get(VertebrateQuery.class).families().getByName(VIPERIDAE).orElseThrow().description()
                .isPlaceholderText()).isTrue();
        assertThat(nte.get(VertebrateQuery.class).genera().getByName(CROTALUS).orElseThrow().description().isPlaceholderText()).isTrue();
        assertThat(nte.counts().violations("VertebrateDescriptionCommandImpl.describe.genusDescriptionWritten")).hasSize(1);
    }

    @Test
    void describe_leavesARealDescription_andCountsTheSkip() {
        VertebrateCommand.DescriptionCommand command = command(true);
        Description before = storedOrderDescription();
        assertThat(before.isPlaceholderText()).isFalse();

        command.describe(Set.of(SQUAMATA));

        assertThat(storedOrderDescription()).isEqualTo(before);
        assertThat(nte.counts().violations("VertebrateDescriptionCommandImpl.describe.isPlaceholder")).hasSize(1);
        assertThat(model().userPrompts()).isEmpty();
    }

    @Test
    void describe_skipsARankNotCatalogued() {
        VertebrateCommand.DescriptionCommand command = command(true);

        command.describe(Set.of(VertebrateFamilyName.of("nowhere-aceae")));

        assertThat(nte.counts().violations("VertebrateDescriptionCommandImpl.describe.rankCatalogued")).hasSize(1);
        assertThat(model().userPrompts()).isEmpty();
    }

    @Test
    void describe_onFallback_keepsThePlaceholder() {
        VertebrateCommand.DescriptionCommand command = command(false);
        storeOrderDescription(Description.PLACEHOLDER);

        command.describe(Set.of(SQUAMATA));

        assertThat(storedOrderDescription().isPlaceholderText()).isTrue();
        assertThat(nte.counts().violations("VertebrateDescriptionCommandImpl.describe.orderDescriptionWritten"))
                .hasSize(1);
    }

    /** The gannets: EOL's test hierarchy keeps them under Aves, Suliformes, Sulidae, and gives the order no page. */
    private static final VertebrateGenusName GANNETS = VertebrateGenusName.of("morus");

    @Test
    void describe_writesABirdGenus_andTellsTheWriterToSayNothingOfDanger() {
        VertebrateCommand.DescriptionCommand command = command(true);
        Description real = storedOrderDescription();
        VertebrateCommand vertebrates = nte.get(VertebrateCommand.class);
        VertebrateOrderName suliformes = VertebrateOrderName.of("suliformes");
        VertebrateFamilyName sulidae = VertebrateFamilyName.of("sulidae");
        vertebrates.orders().insert(new VertebrateOrder(suliformes, VertebrateGroup.BIRD, TaxonomicOrder.of("Suliformes"),
                real, Set.of(), CladeName.of("aves"), null));
        vertebrates.families().insert(new VertebrateFamily(sulidae, suliformes, TaxonomicFamily.of("Sulidae"), real,
                Set.of(), null, null));
        vertebrates.genera().insert(new VertebrateGenus(GANNETS, sulidae, TaxonomicFamily.of("Sulidae"),
                TaxonomicGenus.of("Morus"), Description.PLACEHOLDER, Set.of(), null));

        command.describe(Set.of(GANNETS));

        VertebrateGenus described = nte.get(VertebrateQuery.class).genera().getByName(GANNETS).orElseThrow();
        assertThat(described.description().preschool())
                .isEqualTo(TextGenerationServiceMock.written("Morus", "descriptionPreschool"));
        assertThat(described.eolPage()).as("the bird genus, not the mulberry of the same name")
                .isEqualTo(EolPageId.of("45509064"));
        assertThat(model().userPrompts()).singleElement().satisfies(call -> assertThat(call)
                .contains("> Aves >").contains(VertebrateRankDescriber.SAY_NOTHING_OF_DANGER));
    }

    @Test
    void describe_refusesANullSet() {
        VertebrateCommand.DescriptionCommand command = command(true);

        assertThatThrownBy(() -> command.describe(null)).isInstanceOf(InvariantViolationException.class);

        assertThat(model().userPrompts()).isEmpty();
    }

    @Test
    void describe_aFactCitationThatBreaksItsRules_isLeftOut_andTheFactsAreStillStated() {
        EolPageId page = EolPageId.of("1704");
        OnlineSource untitled = Eol.citation(CitationName.of("eol-fact-untitled"), page, "", null, null, null);
        OnlineSource valid = Eol.citation(CitationName.of("eol-fact-valid"), page, "A valid fact", null, null, null);
        EolRankSource withFacts = pages -> RankFactsCollection.of(List.of(
                new EolRankFacts(page, "Lives in dry places.", List.of(untitled, valid))));
        command(true);
        VertebrateCommand.DescriptionCommand command = new VertebrateDescriptionCommandImpl(
                new VertebrateRankDescriber(nte.get(EolHierarchyQuery.class), withFacts,
                        nte.get(LibraryCommand.class), nte.get(RankDescriptionWriter.class)),
                nte.get(VertebrateQuery.class), nte.get(VertebrateEntityCommands.class));
        storeOrderDescription(Description.PLACEHOLDER);

        command.describe(Set.of(SQUAMATA));

        assertThat(model().userPrompts()).singleElement().satisfies(call -> assertThat(call).contains("Lives in dry places."));
        assertThat(nte.get(CitationAssociationQuery.class)
                .findBySubject(new EntityRef(new VertebratesDomain(), SQUAMATA))
                .stream().map(CitationAssociation::citationName).toList())
                .contains(valid.name()).doesNotContain(untitled.name());
    }
}
