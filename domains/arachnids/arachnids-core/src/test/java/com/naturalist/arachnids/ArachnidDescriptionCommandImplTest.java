package com.naturalist.arachnids;

import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.Eol;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.EolRankEntityCollections.RankFactsCollection;
import com.naturalist.authority.eol.EolRankFacts;
import com.naturalist.authority.eol.EolRankSource;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.library.CitationAssociation;
import com.naturalist.library.CitationAssociationQuery;
import com.naturalist.library.LibraryCommand;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;
import com.naturalist.taxonomy.TaxonomicSpecies;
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
class ArachnidDescriptionCommandImplTest {

    /** Araneae is in the arachnids seed and in EOL's test hierarchy. */
    private static final ArachnidOrderName ARANEAE = ArachnidOrderName.of("araneae");

    /** In the arachnids seed. */
    private static final ArachnidFamilyName THOMISIDAE = ArachnidFamilyName.of("thomisidae");

    private static final ArachnidGenusName MISUMESSUS = ArachnidGenusName.of("misumessus");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    /** The graph's language model: scripted before a call, read after it. */
    private TextGenerationServiceMock model() {
        return nte.get(TextGenerationServiceMock.class);
    }

    /** The graph's command, over a model that writes (or is unavailable). */
    private ArachnidCommand.DescriptionCommand command(boolean modelWorks) {
        if (!modelWorks) {
            model().unavailable();
        }
        return nte.get(ArachnidCommand.DescriptionCommand.class);
    }

    private void storeOrderDescription(Description description) {
        ArachnidOrder order = nte.get(ArachnidQuery.class).orders().getByName(ARANEAE).orElseThrow();
        nte.get(ArachnidCommand.class).orders().update(order.withDescription(description));
    }

    private Description storedOrderDescription() {
        return nte.get(ArachnidQuery.class).orders().getByName(ARANEAE).orElseThrow().description();
    }

    @Test
    void describe_writesAPlaceholderRank_fromEolsPage() {
        ArachnidCommand.DescriptionCommand command = command(true);
        storeOrderDescription(Description.PLACEHOLDER);

        command.describe(Set.of(ARANEAE));

        assertThat(storedOrderDescription().preschool()).isEqualTo(TextGenerationServiceMock.written("Araneae", "descriptionPreschool"));
        assertThat(model().userPrompts()).singleElement().satisfies(call -> assertThat(call).startsWith("Taxon: Araneae"));
    }

    @Test
    void describe_writesThePagePlacementPutsTheRankOn() {
        ArachnidCommand.DescriptionCommand command = command(true);
        ArachnidOrder order = nte.get(ArachnidQuery.class).orders().getByName(ARANEAE).orElseThrow();
        nte.get(ArachnidCommand.class).orders().update(order.withDescription(Description.PLACEHOLDER)
                .withEolPage(null));

        command.describe(Set.of(ARANEAE));

        assertThat(nte.get(ArachnidQuery.class).orders().getByName(ARANEAE).orElseThrow().eolPage())
                .isEqualTo(EolPageId.of("166"));
    }

    @Test
    void describe_aPageAnotherRankHolds_isCountedAndLeftOff_andTheDescriptionStillLands() {
        ArachnidCommand.DescriptionCommand command = command(true);
        ArachnidOrder order = nte.get(ArachnidQuery.class).orders().getByName(ARANEAE).orElseThrow();
        nte.get(ArachnidCommand.class).orders().update(order.withDescription(Description.PLACEHOLDER)
                .withEolPage(null));
        ArachnidFamily family = nte.get(ArachnidQuery.class).families().getByName(THOMISIDAE).orElseThrow();
        nte.get(ArachnidCommand.class).families().update(family.withEolPage(EolPageId.of("166")));

        command.describe(Set.of(ARANEAE));

        ArachnidOrder stored = nte.get(ArachnidQuery.class).orders().getByName(ARANEAE).orElseThrow();
        assertThat(stored.description().preschool()).isNotEqualTo(Description.PLACEHOLDER.preschool());
        assertThat(stored.eolPage()).isNull();
        assertThat(nte.counts().violations("ArachnidDescriptionCommandImpl.describe.pageHeldByAnotherRank")).hasSize(1);
    }

    @Test
    void describe_ranksOfSeveralKinds_areReadPerKind_andOnlyThoseEolPlacesAreWritten() {
        ArachnidCommand.DescriptionCommand command = command(true);
        storeOrderDescription(Description.PLACEHOLDER);
        ArachnidFamily family = nte.get(ArachnidQuery.class).families().getByName(THOMISIDAE).orElseThrow();
        nte.get(ArachnidCommand.class).families().update(family.withDescription(Description.PLACEHOLDER));
        ArachnidGenus genus = nte.get(ArachnidQuery.class).genera().getByName(MISUMESSUS).orElseThrow();
        nte.get(ArachnidCommand.class).genera().update(genus.withDescription(Description.PLACEHOLDER));

        command.describe(Set.of(ARANEAE, THOMISIDAE, MISUMESSUS));

        assertThat(storedOrderDescription().preschool()).isEqualTo(TextGenerationServiceMock.written("Araneae", "descriptionPreschool"));
        assertThat(model().userPrompts()).as("EOL's test hierarchy places the order and the family, not the genus").hasSize(2);
        assertThat(nte.get(ArachnidQuery.class).families().getByName(THOMISIDAE).orElseThrow().description()
                .preschool()).isEqualTo(TextGenerationServiceMock.written("Thomisidae", "descriptionPreschool"));
        assertThat(nte.get(ArachnidQuery.class).genera().getByName(MISUMESSUS).orElseThrow().description().isPlaceholderText()).isTrue();
        assertThat(nte.counts().violations("ArachnidDescriptionCommandImpl.describe.genusDescriptionWritten")).hasSize(1);
    }

    @Test
    void describe_leavesARealDescription_andCountsTheSkip() {
        ArachnidCommand.DescriptionCommand command = command(true);
        Description before = storedOrderDescription();
        assertThat(before.isPlaceholderText()).isFalse();

        command.describe(Set.of(ARANEAE));

        assertThat(storedOrderDescription()).isEqualTo(before);
        assertThat(nte.counts().violations("ArachnidDescriptionCommandImpl.describe.isPlaceholder")).hasSize(1);
        assertThat(model().userPrompts()).isEmpty();
    }

    @Test
    void describe_skipsARankNotCatalogued() {
        ArachnidCommand.DescriptionCommand command = command(true);

        command.describe(Set.of(ArachnidFamilyName.of("nowhere-aceae")));

        assertThat(nte.counts().violations("ArachnidDescriptionCommandImpl.describe.rankCatalogued")).hasSize(1);
        assertThat(model().userPrompts()).isEmpty();
    }

    @Test
    void describe_onFallback_keepsThePlaceholder() {
        ArachnidCommand.DescriptionCommand command = command(false);
        storeOrderDescription(Description.PLACEHOLDER);

        command.describe(Set.of(ARANEAE));

        assertThat(storedOrderDescription().isPlaceholderText()).isTrue();
        assertThat(nte.counts().violations("ArachnidDescriptionCommandImpl.describe.orderDescriptionWritten"))
                .hasSize(1);
    }

    /** The crab spider: EOL's test hierarchy places it under Araneae, Thomisidae, Misumena (species page 1253632). */
    private static final ArachnidSpeciesName VATIA = ArachnidSpeciesName.of("misumena-vatia");

    @Test
    void describe_writesASpecies_fromItsPagesFacts_andCitesThem() {
        OnlineSource fact = Eol.citation(CitationName.of("eol-fact-misumena-vatia-test"), EolPageId.of("1253632"),
                "Misumena vatia -- a TraitBank fact", null, null, null);
        // the test hierarchy holds no TraitBank fact for the species' page: a source that has one
        EolRankSource withFacts = pages -> RankFactsCollection.of(pages.contains(EolPageId.of("1253632"))
                ? List.of(new EolRankFacts(EolPageId.of("1253632"), "Lives on flowers.", List.of(fact)))
                : List.of());
        command(true);
        // the graph builds the real source, so a source with a fact is handed to a describer built here
        ArachnidCommand.DescriptionCommand command = new ArachnidDescriptionCommandImpl(
                new ArachnidRankDescriber(nte.get(EolHierarchyQuery.class), withFacts,
                        nte.get(LibraryCommand.class), nte.get(RankDescriptionWriter.class)),
                nte.get(ArachnidQuery.class), nte.get(ArachnidEntityCommands.class));
        ArachnidCommand arachnids = nte.get(ArachnidCommand.class);
        Description real = nte.get(ArachnidQuery.class).families().getByName(THOMISIDAE).orElseThrow().description();
        arachnids.genera().insert(new ArachnidGenus(ArachnidGenusName.of("misumena"), THOMISIDAE,
                TaxonomicFamily.of("Thomisidae"), TaxonomicGenus.of("Misumena"), real, Set.of(), null));
        arachnids.species().insert(new ArachnidSpecies(VATIA, ArachnidGenusName.of("misumena"),
                TaxonomicSpecies.of("vatia"), Description.PLACEHOLDER, Set.of(), HuntingStrategy.AMBUSH,
                null, null));

        command.describe(Set.of(VATIA));

        ArachnidSpecies described = nte.get(ArachnidQuery.class).species().getByName(VATIA).orElseThrow();
        assertThat(described.description().preschool()).isEqualTo(TextGenerationServiceMock.written("Misumena vatia", "descriptionPreschool"));
        assertThat(described.huntingStrategy()).as("only the description is replaced").isEqualTo(HuntingStrategy.AMBUSH);
        assertThat(model().userPrompts()).singleElement().satisfies(call -> assertThat(call).contains("Lives on flowers."));
        assertThat(nte.get(CitationAssociationQuery.class).findBySubject(new EntityRef(new ArachnidsDomain(), VATIA))
                .stream().map(CitationAssociation::citationName).toList())
                .containsExactly(fact.name());
    }

    @Test
    void describe_refusesANullSet() {
        ArachnidCommand.DescriptionCommand command = command(true);

        assertThatThrownBy(() -> command.describe(null)).isInstanceOf(InvariantViolationException.class);

        assertThat(model().userPrompts()).isEmpty();
    }

    @Test
    void describe_aFactCitationThatBreaksItsRules_isLeftOut_andTheFactsAreStillStated() {
        EolPageId page = EolPageId.of("166");
        OnlineSource untitled = Eol.citation(CitationName.of("eol-fact-untitled"), page, "", null, null, null);
        OnlineSource valid = Eol.citation(CitationName.of("eol-fact-valid"), page, "A valid fact", null, null, null);
        EolRankSource withFacts = pages -> RankFactsCollection.of(List.of(
                new EolRankFacts(page, "Lives on flowers.", List.of(untitled, valid))));
        command(true);
        ArachnidCommand.DescriptionCommand command = new ArachnidDescriptionCommandImpl(
                new ArachnidRankDescriber(nte.get(EolHierarchyQuery.class), withFacts,
                        nte.get(LibraryCommand.class), nte.get(RankDescriptionWriter.class)),
                nte.get(ArachnidQuery.class), nte.get(ArachnidEntityCommands.class));
        storeOrderDescription(Description.PLACEHOLDER);

        command.describe(Set.of(ARANEAE));

        assertThat(model().userPrompts()).singleElement().satisfies(call -> assertThat(call).contains("Lives on flowers."));
        assertThat(nte.get(CitationAssociationQuery.class)
                .findBySubject(new EntityRef(new ArachnidsDomain(), ARANEAE))
                .stream().map(CitationAssociation::citationName).toList())
                .contains(valid.name()).doesNotContain(untitled.name());
    }
}
