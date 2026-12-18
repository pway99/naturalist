package com.naturalist.insects;

import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.EolRankSource;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.library.CitationAssociationQuery;
import com.naturalist.taxonomy.TaxonomicSpecies;
import com.naturalist.textgeneration.TextGenerationService;
import com.naturalist.vision.ToolResult;
import com.naturalist.taxonomy.OrganismFeatureAssignment;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Ranks whose description is still the placeholder are described together in the background; only a real
 * description, written from EOL's facts for the rank's page and cited, is kept.
 */
class InsectDescriptionCommandImplTest {

    /** Hymenoptera > Apidae in EOL's hierarchy (page 677); its description is a placeholder only when a test stores one. */
    private static final InsectGenusName GENUS = TestInsectsIdentifiers.InsectGenus.Apis.name;

    private static final InsectFamilyName FAMILY = TestInsectsIdentifiers.InsectFamily.Apidae.name;

    /** In the catalogue with real text, and not in EOL's test hierarchy. */
    private static final InsectFamilyName UNKNOWN_TO_EOL = TestInsectsIdentifiers.InsectFamily.Syrphidae.name;

    /** Lepidoptera's EOL page (747) holds TraitBank facts, so its description cites them. */
    private static final InsectOrderName CITED_ORDER = InsectOrderName.of("lepidoptera");

    private static final String WRITTEN = """
            {"descriptionPreschool": "A bee.", "descriptionElementary": "e",
             "descriptionSecondary": "s", "descriptionUniversity": "u", "features": ["buzzes", "stings"]}
            """;

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    private final List<String> modelCalls = new ArrayList<String>();

    /** Hands the insects context a model that writes (or fails). */
    private InsectCommand.DescriptionCommand command(boolean modelWorks) {
        TextGenerationService writing = (tool, system, user) -> {
            modelCalls.add(user);
            if (!modelWorks) {
                throw new IllegalStateException("model is down");
            }
            return new ToolResult("describe_taxon", WRITTEN);
        };
        nte.context(InsectsTestContextInternal.class).fake(TextGenerationService.class, writing);
        return nte.get(InsectCommand.DescriptionCommand.class);
    }

    /** The citations EOL's facts for Lepidoptera's page carry. */
    private List<OnlineSource> lepidopteraCitations() {
        return nte.get(EolRankSource.class).factsFor(EolPageId.of("747")).orElseThrow().citations();
    }

    private void storeDescription(Description description) {
        InsectFamilyInfo family = nte.get(InsectQuery.class).families().getByName(FAMILY).orElseThrow();
        nte.get(InsectCommand.class).families().update(family.withDescription(description));
    }

    private void storeGenusDescription(InsectGenusName name, Description description) {
        InsectGenusInfo genus = nte.get(InsectQuery.class).genera().getByName(name).orElseThrow();
        nte.get(InsectCommand.class).genera().update(genus.withDescription(description));
    }

    private Description storedDescription() {
        return nte.get(InsectQuery.class).families().getByName(FAMILY).orElseThrow().description();
    }

    @Test
    void describe_writesEachPlaceholderRank_fromOnePlacementAndOneFactsRead() {
        InsectCommand.DescriptionCommand command = command(true);
        storeDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION);
        storeGenusDescription(GENUS, RankDescriptionWriter.FALLBACK_DESCRIPTION);

        command.describe(Set.of(FAMILY, GENUS));

        assertThat(storedDescription().preschool()).isEqualTo("A bee.");
        assertThat(nte.get(InsectQuery.class).genera().getByName(GENUS).orElseThrow().description().preschool())
                .isEqualTo("A bee.");
        assertThat(modelCalls).hasSize(2);
        assertThat(nte.get(EolRankSource.class).factsFor(EolPageId.of("677")).orElseThrow().citations())
                .allSatisfy(citation -> assertThat(nte.get(CitationAssociationQuery.class)
                        .findByCitationName(citation.name()).stream().map(a -> a.subject()).toList())
                        .contains(new EntityRef(new InsectsDomain(), FAMILY)));
    }

    @Test
    void describe_writesThePagePlacementPutsTheRankOn() {
        InsectCommand.DescriptionCommand command = command(true);
        InsectFamilyInfo family = nte.get(InsectQuery.class).families().getByName(FAMILY).orElseThrow();
        nte.get(InsectCommand.class).families().update(family.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION)
                .withEolPage(null));

        command.describe(Set.of(FAMILY));

        assertThat(nte.get(InsectQuery.class).families().getByName(FAMILY).orElseThrow().eolPage())
                .isEqualTo(EolPageId.of("677"));
    }

    @Test
    void describe_aPageAnotherRankHolds_isCountedAndLeftOff_andTheDescriptionStillLands() {
        InsectCommand.DescriptionCommand command = command(true);
        InsectFamilyInfo family = nte.get(InsectQuery.class).families().getByName(FAMILY).orElseThrow();
        nte.get(InsectCommand.class).families().update(family.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION)
                .withEolPage(null));
        InsectGenusInfo genus = nte.get(InsectQuery.class).genera().getByName(GENUS).orElseThrow();
        nte.get(InsectCommand.class).genera().update(genus.withEolPage(EolPageId.of("677")));

        command.describe(Set.of(FAMILY));

        InsectFamilyInfo stored = nte.get(InsectQuery.class).families().getByName(FAMILY).orElseThrow();
        assertThat(stored.description().preschool()).isEqualTo("A bee.");
        assertThat(stored.eolPage()).isNull();
        assertThat(nte.counts().violations("InsectDescriptionCommandImpl.describe.pageHeldByAnotherRank")).hasSize(1);
    }

    @Test
    void describe_writesTheRanksFeatures() {
        InsectCommand.DescriptionCommand command = command(true);
        storeDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION);

        command.describe(Set.of(FAMILY));

        assertThat(nte.get(InsectQuery.class).features().findByRankName(FAMILY).groups())
                .filteredOn(group -> group.rank().equals(FAMILY))
                .singleElement()
                .satisfies(group -> assertThat(group.features()).extracting(InsectFeature::value)
                        .containsExactly("buzzes", "stings"));
    }

    /**
     * A feature is assigned to a rank once: one the rank already carries is not written again, so its assignment is
     * left as it stands (the Postgres store refuses the repeated pair and the rank's whole write rolls back).
     */
    @Test
    void describe_aFeatureTheRankAlreadyCarries_isNotWrittenAgain() {
        InsectCommand.DescriptionCommand command = command(true);
        storeDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION);
        InsectFeature stings = InsectFeature.of(InsectFeatureId.create(), "stings");
        nte.getNamed(InsectFeatureTestEntitySource.class).insert(stings);
        InsectFeatureAssignmentId carried = InsectFeatureAssignmentId.create();
        nte.getNamed(InsectFeatureAssignmentTestEntitySource.class)
                .insert(OrganismFeatureAssignment.of(carried, stings.id(), FAMILY, 5));

        command.describe(Set.of(FAMILY));

        assertThat(nte.get(InsectQuery.class).features().findAssignedTo(Set.of(FAMILY)).stream())
                .extracting(InsectFeature::value)
                .containsExactlyInAnyOrder("buzzes", "stings");
        assertThat(nte.getNamed(InsectFeatureAssignmentTestEntitySource.class).getByName(carried).orElseThrow()
                .ordinal())
                .as("the carried assignment is not written again")
                .isEqualTo(5);
    }

    @Test
    void describe_leavesARealDescription_andCountsTheSkip() {
        InsectCommand.DescriptionCommand command = command(true);
        Description before = storedDescription();
        assertThat(RankDescriptionWriter.isPlaceholder(before)).isFalse();

        command.describe(Set.of(FAMILY));

        assertThat(storedDescription()).isEqualTo(before);
        assertThat(nte.counts().violations("InsectDescriptionCommandImpl.describe.isPlaceholder")).hasSize(1);
        assertThat(modelCalls).isEmpty();
    }

    @Test
    void describe_skipsARankNotCatalogued() {
        InsectCommand.DescriptionCommand command = command(true);

        command.describe(Set.of(InsectFamilyName.of("nowhere-idae")));

        assertThat(nte.counts().violations("InsectDescriptionCommandImpl.describe.rankCatalogued")).hasSize(1);
        assertThat(modelCalls).isEmpty();
    }

    @Test
    void describe_onFallback_keepsThePlaceholder_andCitesNothing() {
        InsectCommand.DescriptionCommand command = command(false);
        InsectOrderInfo info = nte.get(InsectQuery.class).orders().getByName(CITED_ORDER).orElseThrow();
        nte.get(InsectCommand.class).orders().update(info.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));

        command.describe(Set.of(CITED_ORDER));

        assertThat(RankDescriptionWriter.isPlaceholder(
                nte.get(InsectQuery.class).orders().getByName(CITED_ORDER).orElseThrow().description())).isTrue();
        assertThat(nte.counts().violations("InsectDescriptionCommandImpl.describe.orderDescriptionWritten"))
                .hasSize(1);
        assertThat(lepidopteraCitations()).allSatisfy(citation -> assertThat(nte.get(CitationAssociationQuery.class)
                .findByCitationName(citation.name()).stream().map(a -> a.subject()).toList())
                .doesNotContain(new EntityRef(new InsectsDomain(), CITED_ORDER)));
    }

    /** A feature longer than the catalogue keeps: the rank's write fails on it. */
    private static final String TOO_LONG = "x".repeat(InsectFeature.MAX_VALUE_LENGTH + 1);

    @Test
    void describe_oneRankFailing_keepsItsPlaceholder_andTheNextIsStillWritten() {
        String familyPrompt = "Taxon: " + nte.get(InsectQuery.class).families().getByName(FAMILY).orElseThrow()
                .displayName();
        nte.context(InsectsTestContextInternal.class).fake(TextGenerationService.class, (tool, system, user) -> {
            modelCalls.add(user);
            // the family's features break the catalogue's rules, so its write fails
            return new ToolResult("describe_taxon", user.startsWith(familyPrompt)
                    ? WRITTEN.replace("\"stings\"", "\"" + TOO_LONG + "\"") : WRITTEN);
        });
        InsectCommand.DescriptionCommand command = nte.get(InsectCommand.DescriptionCommand.class);
        storeDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION);
        storeGenusDescription(GENUS, RankDescriptionWriter.FALLBACK_DESCRIPTION);

        command.describe(Set.of(FAMILY, GENUS));

        assertThat(modelCalls).hasSize(2);
        assertThat(RankDescriptionWriter.isPlaceholder(storedDescription())).as("the family's write failed whole").isTrue();
        assertThat(nte.get(InsectQuery.class).genera().getByName(GENUS).orElseThrow().description().preschool())
                .isEqualTo("A bee.");
        assertThat(nte.counts().violations("InsectDescriptionCommandImpl.describe.sqlUpdateRank")).hasSize(1);
    }

    /** Polistes aurifer's EOL page (985049) holds TraitBank facts; the catalogue holds its genus, not the species. */
    private static final InsectSpeciesName AURIFER = InsectSpeciesName.of("polistes-aurifer");

    @Test
    void describe_writesASpecies_fromItsPagesFacts_andCitesThem() {
        InsectCommand.DescriptionCommand command = command(true);
        nte.get(InsectCommand.class).species().insert(new InsectSpeciesInfo(AURIFER, InsectGenusName.of("polistes"),
                TaxonomicSpecies.of("aurifer"), RankDescriptionWriter.FALLBACK_DESCRIPTION, Set.of(), null, null,
                null, null, null, null, null, null, null, null));

        command.describe(Set.of(AURIFER));

        assertThat(nte.get(InsectQuery.class).species().getByName(AURIFER).orElseThrow().description().preschool())
                .isEqualTo("A bee.");
        assertThat(modelCalls).hasSize(1);
        List<OnlineSource> facts = nte.get(EolRankSource.class).factsFor(EolPageId.of("985049")).orElseThrow()
                .citations();
        assertThat(facts).as("page 985049 has TraitBank facts").isNotEmpty();
        assertThat(facts).allSatisfy(citation -> assertThat(nte.get(CitationAssociationQuery.class)
                .findByCitationName(citation.name()).stream().map(a -> a.subject()).toList())
                .contains(new EntityRef(new InsectsDomain(), AURIFER)));
    }

    @Test
    void describe_refusesANullSet_andASubspecies() {
        InsectCommand.DescriptionCommand command = command(true);

        assertThatThrownBy(() -> command.describe(null)).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> command.describe(Set.of(InsectSubspeciesName.of("battus-philenor-hirsuta"))))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(modelCalls).isEmpty();
    }
}
