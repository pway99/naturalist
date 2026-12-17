package com.naturalist.insects;

import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.AuthoritySource;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.EolRankEntityCollections.RankFactsCollection;
import com.naturalist.authority.eol.EolRankSource;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.hierarchy.EolPlacement;
import com.naturalist.authority.eol.hierarchy.EolProposedLineage;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.WebAddress;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.library.CitationAttribution;
import com.naturalist.library.LibraryCommand;
import com.naturalist.textgeneration.TextGenerationService;
import com.naturalist.vision.ToolResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** The describer reads EOL's facts for every rank's page together, and writes each rank from its own. */
class InsectRankDescriberTest {

    private static final AuthoritySource SOURCE = new AuthoritySource("test", "Test Authority");
    private static final AuthorityReference REF =
            new AuthorityReference(SOURCE, WebAddress.of("https://test.example.com/syrphidae"));

    /** A Californian mantis: EOL's hierarchy holds its order (page 416), family (418) and genus (50565). */
    private static final EolProposedLineage MANTIS = new EolProposedLineage("Animalia", "Insecta", "Mantodea",
            "Mantidae", "Stagmomantis", "Stagmomantis californica");
    private static final InsectOrderName MANTODEA = InsectOrderName.of("mantodea");
    private static final InsectFamilyName MANTIDAE = InsectFamilyName.of("mantidae");
    private static final InsectGenusName STAGMOMANTIS = InsectGenusName.of("stagmomantis");

    private static final String WRITTEN = """
            {"descriptionPreschool": "A mantis.", "descriptionElementary": "e",
             "descriptionSecondary": "s", "descriptionUniversity": "u", "features": ["prays"]}
            """;

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    private static OnlineSource citation(String slug) {
        return new OnlineSource(CitationName.of(slug), REF, "Fact " + slug, null, null, null);
    }

    private static LibraryCommand recording(List<CitationAttribution> received, boolean failFirst) {
        return new LibraryCommand() {
            @Override
            public CitationCommand citations() {
                throw new UnsupportedOperationException();
            }

            @Override
            public CitationAssociationCommand citationAssociations() {
                throw new UnsupportedOperationException();
            }

            @Override
            public void attributeCitation(CitationAttribution attribution) {
                boolean first = received.isEmpty();
                received.add(attribution);
                if (failFirst && first) {
                    throw new IllegalStateException("library is down");
                }
            }
        };
    }

    /** A model that writes, recording each user prompt. */
    private static TextGenerationService writing(List<String> prompts) {
        return (tool, system, user) -> {
            prompts.add(user);
            return new ToolResult("describe_taxon", WRITTEN);
        };
    }

    private InsectRankDescriber describer(EolRankSource rankSource, TextGenerationService textGeneration) {
        return new InsectRankDescriber(nte.get(EolHierarchyQuery.class), rankSource, textGeneration,
                recording(new ArrayList<>(), false));
    }

    private static Map<InsectRankName, String> mantisRanks() {
        Map<InsectRankName, String> ranks = new LinkedHashMap<InsectRankName, String>();
        ranks.put(STAGMOMANTIS, "Stagmomantis");
        ranks.put(MANTIDAE, "Mantidae");
        ranks.put(MANTODEA, "Mantodea");
        return ranks;
    }

    @Test
    void describe_ranksWithPages_readTheirFactsInOneCallAndWriteEachFromItsOwn() {
        EolRankSource real = nte.get(EolRankSource.class);
        List<Set<EolPageId>> calls = new ArrayList<Set<EolPageId>>();
        EolRankSource counting = new EolRankSource() {
            @Override
            public RankFactsCollection factsFor(Set<EolPageId> pages) {
                calls.add(pages);
                return real.factsFor(pages);
            }

            @Override
            public RankFactsCollection factsFor(EolLineage lineage, Set<EolPageId> pages) {
                calls.add(pages);
                return real.factsFor(lineage, pages);
            }
        };
        List<String> prompts = new ArrayList<String>();

        Map<InsectRankName, InsectRankDescriber.DescribedRank> described =
                describer(counting, writing(prompts)).describe(mantisRanks(), MANTIS, null);

        assertThat(calls).as("one read of the facts, however many ranks").singleElement()
                .isEqualTo(Set.of(EolPageId.of("416"), EolPageId.of("418"), EolPageId.of("50565")));
        RankFactsCollection facts = real.factsFor(calls.getFirst());
        assertThat(prompts).hasSize(3);
        assertThat(prompts).anySatisfy(prompt -> assertThat(prompt).startsWith("Taxon: Mantodea")
                .contains(facts.forPage(EolPageId.of("416")).orElseThrow().text()));
        assertThat(described.get(MANTODEA).written().description().preschool()).isEqualTo("A mantis.");
        assertThat(described.get(MANTODEA).page()).as("the page of the order's own step").isEqualTo(EolPageId.of("416"));
        assertThat(described.get(MANTIDAE).page()).isEqualTo(EolPageId.of("418"));
        assertThat(described.get(STAGMOMANTIS).page()).isEqualTo(EolPageId.of("50565"));
        assertThat(described.get(MANTODEA).citations()).as("the facts of the order's own page")
                .isNotEmpty()
                .containsExactlyElementsOf(facts.forPage(EolPageId.of("416")).orElseThrow().citations());
    }

    @Test
    void describesASpecies() {
        EolHierarchyQuery hierarchy = nte.get(EolHierarchyQuery.class);
        EolPageId page = EolPageId.of("985049");
        EolPlacement placed = new EolPlacement(hierarchy.taxa().byPageId(page).orElseThrow(),
                hierarchy.taxa().lineage(page).orElseThrow(), List.of(),
                hierarchy.releases().current().orElseThrow().name());
        InsectSpeciesName aurifer = InsectSpeciesName.of("polistes-aurifer");
        EolProposedLineage lineage = new EolProposedLineage(null, "Insecta", "Hymenoptera", "Vespidae", "Polistes",
                "Polistes aurifer");
        List<String> prompts = new ArrayList<String>();

        InsectRankDescriber.DescribedRank described = describer(nte.get(EolRankSource.class), writing(prompts))
                .describe(Map.of(aurifer, "Polistes aurifer"), lineage, placed).get(aurifer);

        assertThat(RankDescriptionWriter.isPlaceholder(described.written().description())).isFalse();
        assertThat(described.written().description().preschool()).isEqualTo("A mantis.");
        assertThat(described.citations()).as("the facts of the species' own page").isNotEmpty();
        assertThat(prompts).singleElement()
                .satisfies(prompt -> assertThat(prompt).startsWith("Taxon: Polistes aurifer"));
    }

    @Test
    void describe_withThePlacementTheCallerHas_placesNothingAgainAndWritesFromTheFacts() {
        EolPlacement placed = nte.get(EolHierarchyQuery.class).taxa().place(MANTIS);
        List<String> prompts = new ArrayList<String>();

        Map<InsectRankName, InsectRankDescriber.DescribedRank> described =
                describer(nte.get(EolRankSource.class), writing(prompts)).describe(mantisRanks(), MANTIS, placed);

        assertThat(prompts).hasSize(3);
        assertThat(described.get(MANTODEA).citations()).isNotEmpty();
    }

    @Test
    void describe_aRankEolDoesNotPlace_isThePlaceholderWithNoModelCall() {
        List<String> prompts = new ArrayList<String>();
        EolProposedLineage hoverFly = new EolProposedLineage(null, "Insecta", "Diptera", "Syrphidae", null, null);

        InsectRankDescriber.DescribedRank described = describer(nte.get(EolRankSource.class), writing(prompts))
                .describe(Map.of(InsectFamilyName.of("syrphidae"), "Syrphidae"), hoverFly, null)
                .get(InsectFamilyName.of("syrphidae"));

        assertThat(RankDescriptionWriter.isPlaceholder(described.written().description())).isTrue();
        assertThat(described.written().fallback()).isTrue();
        assertThat(described.citations()).isEmpty();
        assertThat(prompts).isEmpty();
        assertThat(described.page()).as("EOL placed it nowhere").isNull();
    }

    @Test
    void describe_aPlacedRankWithNoFacts_isWrittenFromItsLineageAndCitesNothing() {
        List<String> prompts = new ArrayList<String>();

        InsectRankDescriber.DescribedRank described = describer(pages -> RankFactsCollection.empty(), writing(prompts))
                .describe(Map.of(MANTODEA, "Mantodea"), MANTIS, null).get(MANTODEA);

        assertThat(described.written().fallback()).isFalse();
        assertThat(described.citations()).isEmpty();
        assertThat(prompts).singleElement().satisfies(prompt -> assertThat(prompt)
                .contains("Lineage in the Encyclopedia of Life, root first: ")
                .contains("Mantodea (order)"));
    }

    @Test
    void describe_whenTheRankSourceFails_writesFromTheLineageAndNoticesTheFailure() {
        List<String> prompts = new ArrayList<String>();
        EolRankSource failing = pages -> {
            throw new IllegalStateException("EOL is down");
        };

        Map<InsectRankName, InsectRankDescriber.DescribedRank> described =
                describer(failing, writing(prompts)).describe(mantisRanks(), MANTIS, null);

        assertThat(prompts).hasSize(3).allSatisfy(prompt -> assertThat(prompt)
                .contains("Lineage in the Encyclopedia of Life, root first: "));
        assertThat(described.values()).allSatisfy(rank -> assertThat(rank.citations()).isEmpty());
        assertThat(nte.counts().violations("InsectRankDescriber.describe.factsLookup")).hasSize(1);
    }

    @Test
    void describe_whenTheWriterFallsBack_citesNothing() {
        TextGenerationService failing = (tool, system, user) -> {
            throw new IllegalStateException("model is down");
        };

        InsectRankDescriber.DescribedRank described = describer(nte.get(EolRankSource.class), failing)
                .describe(Map.of(MANTODEA, "Mantodea"), MANTIS, null).get(MANTODEA);

        assertThat(described.written().fallback()).isTrue();
        assertThat(described.citations()).isEmpty();
    }

    @Test
    void describe_noRanks_readsNothing() {
        List<Set<EolPageId>> calls = new ArrayList<Set<EolPageId>>();
        EolRankSource counting = pages -> {
            calls.add(pages);
            return RankFactsCollection.empty();
        };

        assertThat(describer(counting, writing(new ArrayList<>())).describe(Map.of(), MANTIS, null)).isEmpty();
        assertThat(calls).isEmpty();
    }

    @Test
    void cite_attributesEachCitationToTheRankWithTheFactNote() {
        List<CitationAttribution> received = new ArrayList<CitationAttribution>();
        InsectRankDescriber describer = new InsectRankDescriber(nte.get(EolHierarchyQuery.class),
                nte.get(EolRankSource.class), writing(new ArrayList<>()), recording(received, false));
        List<OnlineSource> cited = List.of(citation("fact-a"), citation("fact-b"));

        describer.cite(MANTIDAE, cited);

        assertThat(received).hasSize(2);
        assertThat(received).extracting(CitationAttribution::citation).containsExactlyElementsOf(cited);
        assertThat(received).allSatisfy(attribution -> {
            assertThat(attribution.subject()).isEqualTo(new EntityRef(new InsectsDomain(), (EntityName) MANTIDAE));
            assertThat(attribution.note()).isEqualTo(InsectRankDescriber.FACT_NOTE);
        });
    }

    @Test
    void cite_oneFailingAttribution_stillAttributesTheOthers() {
        List<CitationAttribution> received = new ArrayList<CitationAttribution>();
        InsectRankDescriber describer = new InsectRankDescriber(nte.get(EolHierarchyQuery.class),
                nte.get(EolRankSource.class), writing(new ArrayList<>()), recording(received, true));

        describer.cite(MANTIDAE, List.of(citation("fact-a"), citation("fact-b")));

        assertThat(received).hasSize(2);
    }
}
