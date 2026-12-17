package com.naturalist.arachnids;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.RankDescriptionWriter;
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
class ArachnidDescriptionCommandImplTest {

    /** Araneae is in the arachnids seed and in EOL's test hierarchy. */
    private static final ArachnidOrderName ARANEAE = ArachnidOrderName.of("araneae");

    /** In the arachnids seed. */
    private static final ArachnidFamilyName THOMISIDAE = ArachnidFamilyName.of("thomisidae");

    private static final ArachnidGenusName MISUMESSUS = ArachnidGenusName.of("misumessus");

    private static final String WRITTEN = """
            {"descriptionPreschool": "A spider.", "descriptionElementary": "e",
             "descriptionSecondary": "s", "descriptionUniversity": "u", "features": []}
            """;

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    private final List<String> modelCalls = new ArrayList<String>();

    /** Hands the arachnids context a model that writes (or fails). */
    private ArachnidCommand.DescriptionCommand command(boolean modelWorks) {
        TextGenerationService writing = (tool, system, user) -> {
            modelCalls.add(user);
            if (!modelWorks) {
                throw new IllegalStateException("model is down");
            }
            return new ToolResult("describe_taxon", WRITTEN);
        };
        nte.context(ArachnidsTestContextInternal.class).fake(TextGenerationService.class, writing);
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
        storeOrderDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION);

        command.describe(Set.of(ARANEAE));

        assertThat(storedOrderDescription().preschool()).isEqualTo("A spider.");
        assertThat(modelCalls).singleElement().satisfies(call -> assertThat(call).startsWith("Taxon: Araneae"));
    }

    @Test
    void describe_ranksOfSeveralKinds_areReadPerKind_andOnlyThoseEolPlacesAreWritten() {
        ArachnidCommand.DescriptionCommand command = command(true);
        storeOrderDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION);
        ArachnidFamily family = nte.get(ArachnidQuery.class).families().getByName(THOMISIDAE).orElseThrow();
        nte.get(ArachnidCommand.class).families().update(family.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));
        ArachnidGenus genus = nte.get(ArachnidQuery.class).genera().getByName(MISUMESSUS).orElseThrow();
        nte.get(ArachnidCommand.class).genera().update(genus.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));

        command.describe(Set.of(ARANEAE, THOMISIDAE, MISUMESSUS));

        assertThat(storedOrderDescription().preschool()).isEqualTo("A spider.");
        assertThat(modelCalls).as("EOL's test hierarchy places the order and the family, not the genus").hasSize(2);
        assertThat(nte.get(ArachnidQuery.class).families().getByName(THOMISIDAE).orElseThrow().description()
                .preschool()).isEqualTo("A spider.");
        assertThat(RankDescriptionWriter.isPlaceholder(
                nte.get(ArachnidQuery.class).genera().getByName(MISUMESSUS).orElseThrow().description())).isTrue();
        assertThat(nte.counts().violations("ArachnidDescriptionCommandImpl.describe.genusDescriptionWritten")).hasSize(1);
    }

    @Test
    void describe_leavesARealDescription_andCountsTheSkip() {
        ArachnidCommand.DescriptionCommand command = command(true);
        Description before = storedOrderDescription();
        assertThat(RankDescriptionWriter.isPlaceholder(before)).isFalse();

        command.describe(Set.of(ARANEAE));

        assertThat(storedOrderDescription()).isEqualTo(before);
        assertThat(nte.counts().violations("ArachnidDescriptionCommandImpl.describe.isPlaceholder")).hasSize(1);
        assertThat(modelCalls).isEmpty();
    }

    @Test
    void describe_skipsARankNotCatalogued() {
        ArachnidCommand.DescriptionCommand command = command(true);

        command.describe(Set.of(ArachnidFamilyName.of("nowhere-aceae")));

        assertThat(nte.counts().violations("ArachnidDescriptionCommandImpl.describe.rankCatalogued")).hasSize(1);
        assertThat(modelCalls).isEmpty();
    }

    @Test
    void describe_onFallback_keepsThePlaceholder() {
        ArachnidCommand.DescriptionCommand command = command(false);
        storeOrderDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION);

        command.describe(Set.of(ARANEAE));

        assertThat(RankDescriptionWriter.isPlaceholder(storedOrderDescription())).isTrue();
        assertThat(nte.counts().violations("ArachnidDescriptionCommandImpl.describe.orderDescriptionWritten"))
                .hasSize(1);
    }

    @Test
    void describe_aHandEditDuringTheModelCall_isNeverOverwritten() {
        Description handWritten = new Description("Spiders, by hand.", "e", "s", "u");
        nte.context(ArachnidsTestContextInternal.class).fake(TextGenerationService.class, (tool, system, user) -> {
            modelCalls.add(user);
            // the admin edits the order while the model writes
            storeOrderDescription(handWritten);
            return new ToolResult("describe_taxon", WRITTEN);
        });
        ArachnidCommand.DescriptionCommand command = nte.get(ArachnidCommand.DescriptionCommand.class);
        storeOrderDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION);

        command.describe(Set.of(ARANEAE));

        assertThat(modelCalls).hasSize(1);
        assertThat(storedOrderDescription()).isEqualTo(handWritten);
        assertThat(nte.counts().violations("ArachnidDescriptionCommandImpl.describe.isPlaceholder")).hasSize(1);
    }

    @Test
    void describe_refusesANullSet_andASpecies() {
        ArachnidCommand.DescriptionCommand command = command(true);

        assertThatThrownBy(() -> command.describe(null)).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> command.describe(Set.of(ArachnidSpeciesName.of("misumessus-oblongus"))))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(modelCalls).isEmpty();
    }
}
