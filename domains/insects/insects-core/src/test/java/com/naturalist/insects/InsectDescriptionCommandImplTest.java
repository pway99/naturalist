package com.naturalist.insects;

import com.naturalist.authority.AuthorityContent;
import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.AuthoritySource;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.ExternalAuthority;
import com.naturalist.authority.OnlineSource;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.WebAddress;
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
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** An admin redescribes a rank whose description is still the placeholder; only a real, cited description is kept. */
class InsectDescriptionCommandImplTest {

    private static final AuthoritySource SOURCE = new AuthoritySource("test", "Test Authority");
    private static final CitationName FACT = CitationName.of("fact-syrphidae");
    private static final InsectFamilyName FAMILY = TestInsectsIdentifiers.InsectFamily.Syrphidae.name;

    private static final String WRITTEN = """
            {"descriptionPreschool": "A hover fly.", "descriptionElementary": "e",
             "descriptionSecondary": "s", "descriptionUniversity": "u", "features": ["hovers"]}
            """;

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    private final List<String> modelCalls = new ArrayList<String>();

    /** Hands the insects context an authority that knows (or does not know) every rank, and a model that writes. */
    private InsectCommand.DescriptionCommand command(boolean authorityKnows, boolean modelWorks) {
        ExternalAuthority authority = new ExternalAuthority() {
            @Override
            public AuthoritySource source() {
                return SOURCE;
            }

            @Override
            public Set<AuthorityReference> lookup(EntityName subject) {
                return authorityKnows
                        ? Set.of(new AuthorityReference(SOURCE, WebAddress.of("https://test.example.com/rank")))
                        : Set.of();
            }

            @Override
            public AuthorityContent fetchContent(AuthorityReference ref) {
                return new AuthorityContent(ref, "Hover flies.",
                        List.of(new OnlineSource(FACT, ref, "A fact", null, null, null)));
            }
        };
        TextGenerationService writing = (tool, system, user) -> {
            modelCalls.add(user);
            if (!modelWorks) {
                throw new IllegalStateException("model is down");
            }
            return new ToolResult("describe_taxon", WRITTEN);
        };
        nte.context(InsectsTestContextInternal.class).fake(ExternalAuthority.class, authority);
        nte.context(InsectsTestContextInternal.class).fake(TextGenerationService.class, writing);
        return nte.get(InsectCommand.DescriptionCommand.class);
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
        InsectCommand.DescriptionCommand command = command(true, true);
        storeDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION);

        Description answered = command.redescribe(FAMILY);

        assertThat(answered.preschool()).isEqualTo("A hover fly.");
        assertThat(storedDescription()).isEqualTo(answered);
    }

    @Test
    void redescribe_aPlaceholderInTheEmDashSpelling_writesTheNewDescription() {
        InsectCommand.DescriptionCommand command = command(true, true);
        String emDash = "Identified via vision \u2014 description pending.";
        Description older = new Description(emDash, emDash, emDash, emDash);
        assertThat(RankDescriptionWriter.isPlaceholder(older)).isTrue();
        storeDescription(older);

        Description answered = command.redescribe(FAMILY);

        assertThat(answered.preschool()).isEqualTo("A hover fly.");
        assertThat(storedDescription()).isEqualTo(answered);
    }

    @Test
    void redescribe_aPlaceholderOrder_writesTheNewDescription() {
        InsectCommand.DescriptionCommand command = command(true, true);
        InsectOrderName order = TestInsectsIdentifiers.InsectOrder.Diptera.name;
        InsectOrderInfo info = nte.get(InsectQuery.class).orders().getByName(order).orElseThrow();
        nte.get(InsectCommand.class).orders().update(info.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));

        Description answered = command.redescribe(order);

        assertThat(answered.preschool()).isEqualTo("A hover fly.");
        assertThat(nte.get(InsectQuery.class).orders().getByName(order).orElseThrow().description())
                .isEqualTo(answered);
    }

    @Test
    void redescribe_aPlaceholderGenus_writesTheNewDescription() {
        InsectCommand.DescriptionCommand command = command(true, true);
        InsectGenusName genus = TestInsectsIdentifiers.InsectGenus.Apis.name;
        InsectGenusInfo info = nte.get(InsectQuery.class).genera().getByName(genus).orElseThrow();
        nte.get(InsectCommand.class).genera().update(info.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));

        Description answered = command.redescribe(genus);

        assertThat(answered.preschool()).isEqualTo("A hover fly.");
        assertThat(nte.get(InsectQuery.class).genera().getByName(genus).orElseThrow().description())
                .isEqualTo(answered);
    }

    @Test
    void redescribe_citesTheFactsOnTheRank() {
        InsectCommand.DescriptionCommand command = command(true, true);
        storeDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION);

        command.redescribe(FAMILY);

        assertThat(nte.get(CitationAssociationQuery.class).findByCitationName(FACT).stream()
                .map(a -> a.subject())
                .toList())
                .contains(new EntityRef(new InsectsDomain(), FAMILY));
    }

    @Test
    void redescribe_aRankWithRealText_isRefusedWithoutAModelCall() {
        InsectCommand.DescriptionCommand command = command(true, true);
        Description before = storedDescription();
        assertThat(RankDescriptionWriter.isPlaceholder(before)).isFalse();

        assertThatThrownBy(() -> command.redescribe(FAMILY))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("isPlaceholder");

        assertThat(modelCalls).isEmpty();
        assertThat(storedDescription()).isEqualTo(before);
    }

    @Test
    void redescribe_aRankEolDoesNotKnow_keepsThePlaceholder() {
        InsectCommand.DescriptionCommand command = command(false, true);
        storeDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION);

        assertThatThrownBy(() -> command.redescribe(FAMILY))
                .isInstanceOf(DescriptionNotWrittenException.class);

        assertThat(RankDescriptionWriter.isPlaceholder(storedDescription())).isTrue();
        assertThat(modelCalls).isEmpty();
    }

    @Test
    void redescribe_whenTheWriterFallsBack_keepsThePlaceholderAndCitesNothing() {
        InsectCommand.DescriptionCommand command = command(true, false);
        storeDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION);

        assertThatThrownBy(() -> command.redescribe(FAMILY))
                .isInstanceOf(DescriptionNotWrittenException.class);

        assertThat(RankDescriptionWriter.isPlaceholder(storedDescription())).isTrue();
        assertThat(nte.get(CitationAssociationQuery.class).findByCitationName(FACT).stream().toList()).isEmpty();
    }

    @Test
    void redescribe_aSpeciesName_isRefused() {
        InsectCommand.DescriptionCommand command = command(true, true);

        assertThatThrownBy(() -> command.redescribe(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(modelCalls).isEmpty();
    }

    @Test
    void redescribe_null_isRefused() {
        InsectCommand.DescriptionCommand command = command(true, true);

        assertThatThrownBy(() -> command.redescribe(null))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void redescribe_aFamilyNotCatalogued_isRefused() {
        InsectCommand.DescriptionCommand command = command(true, true);

        assertThatThrownBy(() -> command.redescribe(InsectFamilyName.of("nowhere-idae")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("rankCatalogued");

        assertThat(modelCalls).isEmpty();
    }
}
