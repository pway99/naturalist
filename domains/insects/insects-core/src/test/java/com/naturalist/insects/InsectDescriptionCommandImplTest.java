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
import com.naturalist.textgeneration.TextGenerationService;
import com.naturalist.vision.ToolResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * An admin redescribes a rank whose description is still the placeholder; only a real description, written from EOL's
 * facts for the rank's page and cited, is kept.
 */
class InsectDescriptionCommandImplTest {

    /** Hymenoptera > Apidae in EOL's hierarchy (page 677); its description is a placeholder only when a test stores one. */
    private static final InsectFamilyName FAMILY = TestInsectsIdentifiers.InsectFamily.Apidae.name;

    /** In the catalogue with real text, and not in EOL's test hierarchy. */
    private static final InsectFamilyName UNKNOWN_TO_EOL = TestInsectsIdentifiers.InsectFamily.Syrphidae.name;

    /** Lepidoptera's EOL page (747) holds TraitBank facts, so its description cites them. */
    private static final InsectOrderName CITED_ORDER = InsectOrderName.of("lepidoptera");

    private static final String WRITTEN = """
            {"descriptionPreschool": "A bee.", "descriptionElementary": "e",
             "descriptionSecondary": "s", "descriptionUniversity": "u", "features": ["buzzes"]}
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

    private Description storedDescription() {
        return nte.get(InsectQuery.class).families().getByName(FAMILY).orElseThrow().description();
    }

    @Test
    void redescribe_aPlaceholderFamily_writesTheNewDescription() {
        InsectCommand.DescriptionCommand command = command(true);
        storeDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION);

        Description answered = command.redescribe(FAMILY);

        assertThat(answered.preschool()).isEqualTo("A bee.");
        assertThat(storedDescription()).isEqualTo(answered);
    }

    @Test
    void redescribe_aPlaceholderInTheEmDashSpelling_writesTheNewDescription() {
        InsectCommand.DescriptionCommand command = command(true);
        String emDash = "Identified via vision \u2014 description pending.";
        Description older = new Description(emDash, emDash, emDash, emDash);
        assertThat(RankDescriptionWriter.isPlaceholder(older)).isTrue();
        storeDescription(older);

        Description answered = command.redescribe(FAMILY);

        assertThat(answered.preschool()).isEqualTo("A bee.");
        assertThat(storedDescription()).isEqualTo(answered);
    }

    @Test
    void redescribe_aPlaceholderOrder_writesTheNewDescription() {
        InsectCommand.DescriptionCommand command = command(true);
        InsectOrderName order = TestInsectsIdentifiers.InsectOrder.Diptera.name;
        InsectOrderInfo info = nte.get(InsectQuery.class).orders().getByName(order).orElseThrow();
        nte.get(InsectCommand.class).orders().update(info.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));

        Description answered = command.redescribe(order);

        assertThat(answered.preschool()).isEqualTo("A bee.");
        assertThat(nte.get(InsectQuery.class).orders().getByName(order).orElseThrow().description())
                .isEqualTo(answered);
    }

    @Test
    void redescribe_aPlaceholderGenus_writesTheNewDescription() {
        InsectCommand.DescriptionCommand command = command(true);
        InsectGenusName genus = TestInsectsIdentifiers.InsectGenus.Apis.name;
        InsectGenusInfo info = nte.get(InsectQuery.class).genera().getByName(genus).orElseThrow();
        nte.get(InsectCommand.class).genera().update(info.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));

        Description answered = command.redescribe(genus);

        assertThat(answered.preschool()).isEqualTo("A bee.");
        assertThat(nte.get(InsectQuery.class).genera().getByName(genus).orElseThrow().description())
                .isEqualTo(answered);
    }

    @Test
    void redescribe_citesTheFactsOnTheRank() {
        InsectCommand.DescriptionCommand command = command(true);
        InsectOrderInfo info = nte.get(InsectQuery.class).orders().getByName(CITED_ORDER).orElseThrow();
        nte.get(InsectCommand.class).orders().update(info.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));
        List<OnlineSource> cited = lepidopteraCitations();
        assertThat(cited).as("TraitBank holds facts for Lepidoptera's page").isNotEmpty();

        command.redescribe(CITED_ORDER);

        assertThat(modelCalls).singleElement().satisfies(prompt -> assertThat(prompt)
                .contains(nte.get(EolRankSource.class).factsFor(EolPageId.of("747")).orElseThrow().text()));
        assertThat(cited).allSatisfy(citation -> assertThat(nte.get(CitationAssociationQuery.class)
                .findByCitationName(citation.name()).stream().map(a -> a.subject()).toList())
                .contains(new EntityRef(new InsectsDomain(), CITED_ORDER)));
    }

    @Test
    void redescribe_aRankWithRealText_isRefusedWithoutAModelCall() {
        InsectCommand.DescriptionCommand command = command(true);
        Description before = storedDescription();
        assertThat(RankDescriptionWriter.isPlaceholder(before)).isFalse();

        assertThatThrownBy(() -> command.redescribe(FAMILY))
                .isInstanceOf(DescriptionNotAPlaceholderException.class);

        assertThat(nte.counts().violations("InsectDescriptionCommandImpl.redescribe.isPlaceholder")).hasSize(1);
        assertThat(modelCalls).isEmpty();
        assertThat(storedDescription()).isEqualTo(before);
    }

    @Test
    void redescribe_aRankEolDoesNotKnow_keepsThePlaceholder() {
        InsectCommand.DescriptionCommand command = command(true);
        InsectFamilyInfo info = nte.get(InsectQuery.class).families().getByName(UNKNOWN_TO_EOL).orElseThrow();
        nte.get(InsectCommand.class).families().update(info.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));

        assertThatThrownBy(() -> command.redescribe(UNKNOWN_TO_EOL))
                .isInstanceOf(DescriptionNotWrittenException.class);

        assertThat(RankDescriptionWriter.isPlaceholder(
                nte.get(InsectQuery.class).families().getByName(UNKNOWN_TO_EOL).orElseThrow().description())).isTrue();
        assertThat(modelCalls).isEmpty();
    }

    @Test
    void redescribe_whenTheWriterFallsBack_keepsThePlaceholderAndCitesNothing() {
        InsectCommand.DescriptionCommand command = command(false);
        InsectOrderInfo info = nte.get(InsectQuery.class).orders().getByName(CITED_ORDER).orElseThrow();
        nte.get(InsectCommand.class).orders().update(info.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));

        assertThatThrownBy(() -> command.redescribe(CITED_ORDER))
                .isInstanceOf(DescriptionNotWrittenException.class);

        assertThat(RankDescriptionWriter.isPlaceholder(
                nte.get(InsectQuery.class).orders().getByName(CITED_ORDER).orElseThrow().description())).isTrue();
        assertThat(lepidopteraCitations()).allSatisfy(citation -> assertThat(nte.get(CitationAssociationQuery.class)
                .findByCitationName(citation.name()).stream().map(a -> a.subject()).toList())
                .doesNotContain(new EntityRef(new InsectsDomain(), CITED_ORDER)));
    }

    @Test
    void redescribe_aSpeciesName_isRefused() {
        InsectCommand.DescriptionCommand command = command(true);

        assertThatThrownBy(() -> command.redescribe(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(modelCalls).isEmpty();
    }

    @Test
    void redescribe_null_isRefused() {
        InsectCommand.DescriptionCommand command = command(true);

        assertThatThrownBy(() -> command.redescribe(null))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void redescribe_aFamilyNotCatalogued_isRefused() {
        InsectCommand.DescriptionCommand command = command(true);

        assertThatThrownBy(() -> command.redescribe(InsectFamilyName.of("nowhere-idae")))
                .isInstanceOf(RankNotCataloguedException.class);

        assertThat(nte.counts().violations("InsectDescriptionCommandImpl.redescribe.rankCatalogued")).hasSize(1);
        assertThat(modelCalls).isEmpty();
    }
}
