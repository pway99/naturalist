package com.naturalist.plants;

import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.EolRankSource;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.library.CitationAssociation;
import com.naturalist.library.CitationAssociationQuery;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;
import com.naturalist.taxonomy.TaxonomicOrder;
import com.naturalist.taxonomy.TaxonomicSpecies;
import com.naturalist.textgeneration.TextGenerationService;
import com.naturalist.vision.ToolResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Ranks whose description is still the placeholder are described together in the background; only a real
 * description, written from EOL's facts for the rank's page, is kept.
 */
class PlantDescriptionCommandImplTest {

    /** Lamiales is in the plants seed and in EOL's test hierarchy (page 4300). */
    private static final PlantOrderName LAMIALES = PlantOrderName.of("lamiales");

    /** In the plants seed, and not in EOL's test hierarchy. */
    private static final PlantFamilyName LAMIACEAE = PlantFamilyName.of("lamiaceae");

    private static final PlantGenusName THYMUS = PlantGenusName.of("thymus");

    private static final String WRITTEN = """
            {"descriptionPreschool": "A mint.", "descriptionElementary": "e",
             "descriptionSecondary": "s", "descriptionUniversity": "u", "features": []}
            """;

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    private final List<String> modelCalls = new ArrayList<String>();

    /** Hands the plants context a model that writes (or fails). */
    private PlantCommand.DescriptionCommand command(boolean modelWorks) {
        TextGenerationService writing = (tool, system, user) -> {
            modelCalls.add(user);
            if (!modelWorks) {
                throw new IllegalStateException("model is down");
            }
            return new ToolResult("describe_taxon", WRITTEN);
        };
        nte.context(PlantsTestContextInternal.class).fake(TextGenerationService.class, writing);
        return nte.get(PlantCommand.DescriptionCommand.class);
    }

    private void storeOrderDescription(Description description) {
        PlantOrder order = nte.get(PlantQuery.class).orders().getByName(LAMIALES).orElseThrow();
        nte.get(PlantCommand.class).orders().update(order.withDescription(description));
    }

    private Description storedOrderDescription() {
        return nte.get(PlantQuery.class).orders().getByName(LAMIALES).orElseThrow().description();
    }

    @Test
    void describe_writesAPlaceholderRank_fromEolsPage() {
        PlantCommand.DescriptionCommand command = command(true);
        storeOrderDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION);

        command.describe(Set.of(LAMIALES));

        assertThat(storedOrderDescription().preschool()).isEqualTo("A mint.");
        assertThat(modelCalls).singleElement().satisfies(call -> assertThat(call).startsWith("Taxon: Lamiales"));
    }

    @Test
    void describe_writesThePagePlacementPutsTheRankOn() {
        PlantCommand.DescriptionCommand command = command(true);
        PlantOrder order = nte.get(PlantQuery.class).orders().getByName(LAMIALES).orElseThrow();
        nte.get(PlantCommand.class).orders().update(order.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION)
                .withEolPage(null));

        command.describe(Set.of(LAMIALES));

        assertThat(nte.get(PlantQuery.class).orders().getByName(LAMIALES).orElseThrow().eolPage())
                .isEqualTo(EolPageId.of("4300"));
    }

    @Test
    void describe_aPageAnotherRankHolds_isCountedAndLeftOff_andTheDescriptionStillLands() {
        PlantCommand.DescriptionCommand command = command(true);
        PlantOrder order = nte.get(PlantQuery.class).orders().getByName(LAMIALES).orElseThrow();
        nte.get(PlantCommand.class).orders().update(order.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION)
                .withEolPage(null));
        PlantFamily family = nte.get(PlantQuery.class).families().getByName(LAMIACEAE).orElseThrow();
        nte.get(PlantCommand.class).families().update(family.withEolPage(EolPageId.of("4300")));

        command.describe(Set.of(LAMIALES));

        PlantOrder stored = nte.get(PlantQuery.class).orders().getByName(LAMIALES).orElseThrow();
        assertThat(stored.description().preschool()).isNotEqualTo(RankDescriptionWriter.FALLBACK_DESCRIPTION.preschool());
        assertThat(stored.eolPage()).isNull();
        assertThat(nte.counts().violations("PlantDescriptionCommandImpl.describe.pageHeldByAnotherRank")).hasSize(1);
    }

    @Test
    void describe_ranksOfSeveralKinds_areReadPerKind_andOnlyThoseEolPlacesAreWritten() {
        PlantCommand.DescriptionCommand command = command(true);
        storeOrderDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION);
        PlantFamily family = nte.get(PlantQuery.class).families().getByName(LAMIACEAE).orElseThrow();
        nte.get(PlantCommand.class).families().update(family.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));
        PlantGenus genus = nte.get(PlantQuery.class).genera().getByName(THYMUS).orElseThrow();
        nte.get(PlantCommand.class).genera().update(genus.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));

        command.describe(Set.of(LAMIALES, LAMIACEAE, THYMUS));

        assertThat(storedOrderDescription().preschool()).isEqualTo("A mint.");
        assertThat(modelCalls).as("EOL's test hierarchy places only the order").hasSize(1);
        assertThat(RankDescriptionWriter.isPlaceholder(
                nte.get(PlantQuery.class).families().getByName(LAMIACEAE).orElseThrow().description())).isTrue();
        assertThat(RankDescriptionWriter.isPlaceholder(
                nte.get(PlantQuery.class).genera().getByName(THYMUS).orElseThrow().description())).isTrue();
        assertThat(nte.counts().violations("PlantDescriptionCommandImpl.describe.familyDescriptionWritten")).hasSize(1);
        assertThat(nte.counts().violations("PlantDescriptionCommandImpl.describe.genusDescriptionWritten")).hasSize(1);
    }

    @Test
    void describe_leavesARealDescription_andCountsTheSkip() {
        PlantCommand.DescriptionCommand command = command(true);
        Description before = storedOrderDescription();
        assertThat(RankDescriptionWriter.isPlaceholder(before)).isFalse();

        command.describe(Set.of(LAMIALES));

        assertThat(storedOrderDescription()).isEqualTo(before);
        assertThat(nte.counts().violations("PlantDescriptionCommandImpl.describe.isPlaceholder")).hasSize(1);
        assertThat(modelCalls).isEmpty();
    }

    @Test
    void describe_skipsARankNotCatalogued() {
        PlantCommand.DescriptionCommand command = command(true);

        command.describe(Set.of(PlantFamilyName.of("nowhere-aceae")));

        assertThat(nte.counts().violations("PlantDescriptionCommandImpl.describe.rankCatalogued")).hasSize(1);
        assertThat(modelCalls).isEmpty();
    }

    @Test
    void describe_onFallback_keepsThePlaceholder() {
        PlantCommand.DescriptionCommand command = command(false);
        storeOrderDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION);

        command.describe(Set.of(LAMIALES));

        assertThat(RankDescriptionWriter.isPlaceholder(storedOrderDescription())).isTrue();
        assertThat(nte.counts().violations("PlantDescriptionCommandImpl.describe.orderDescriptionWritten"))
                .hasSize(1);
    }

    /** The coast live oak: EOL's test hierarchy places it under Fagales, Fagaceae, Quercus, its page (1151806) with facts. */
    private static final PlantSpeciesName AGRIFOLIA = PlantSpeciesName.of("quercus-agrifolia");

    /** Catalogues the oak's ranks, the species holding the placeholder: the seed holds none of them. */
    private void catalogueTheOak() {
        PlantCommand plants = nte.get(PlantCommand.class);
        Description real = nte.get(PlantQuery.class).orders().getByName(LAMIALES).orElseThrow().description();
        plants.orders().insert(new PlantOrder(PlantOrderName.of("fagales"), TaxonomicOrder.of("Fagales"), real,
                Set.of(), null, null));
        plants.families().insert(new PlantFamily(PlantFamilyName.of("fagaceae"), PlantOrderName.of("fagales"),
                TaxonomicFamily.of("Fagaceae"), real, Set.of(), null));
        plants.genera().insert(new PlantGenus(PlantGenusName.of("quercus"), PlantFamilyName.of("fagaceae"),
                TaxonomicFamily.of("Fagaceae"), TaxonomicGenus.of("Quercus"), real, Set.of(), null));
        plants.species().insert(new PlantSpecies(AGRIFOLIA, PlantGenusName.of("quercus"), TaxonomicSpecies.of("agrifolia"),
                RankDescriptionWriter.FALLBACK_DESCRIPTION, GrowthHabit.TREE, LifeCycle.PERENNIAL, Set.of(), Set.of(), null));
    }

    @Test
    void describe_writesASpecies_fromItsPagesFacts_andCitesThem() {
        PlantCommand.DescriptionCommand command = command(true);
        catalogueTheOak();

        command.describe(Set.of(AGRIFOLIA));

        PlantSpecies described = nte.get(PlantQuery.class).species().getByName(AGRIFOLIA).orElseThrow();
        assertThat(described.description().preschool()).isEqualTo("A mint.");
        assertThat(described.growthHabit()).as("only the description is replaced").isEqualTo(GrowthHabit.TREE);
        assertThat(modelCalls).singleElement().satisfies(call -> assertThat(call).startsWith("Taxon: Quercus agrifolia"));
        List<OnlineSource> facts = nte.get(EolRankSource.class).factsFor(EolPageId.of("1151806")).orElseThrow()
                .citations();
        assertThat(facts).as("page 1151806 has TraitBank facts").isNotEmpty();
        assertThat(nte.get(CitationAssociationQuery.class).findBySubject(new EntityRef(new PlantsDomain(), AGRIFOLIA))
                .stream().map(CitationAssociation::citationName).toList())
                .containsExactlyInAnyOrderElementsOf(facts.stream().map(OnlineSource::name).toList());
    }

    @Test
    void describe_refusesANullSet() {
        PlantCommand.DescriptionCommand command = command(true);

        assertThatThrownBy(() -> command.describe(null)).isInstanceOf(InvariantViolationException.class);

        assertThat(modelCalls).isEmpty();
    }
}
