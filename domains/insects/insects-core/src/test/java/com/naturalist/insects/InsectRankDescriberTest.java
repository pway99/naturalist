package com.naturalist.insects;

import com.naturalist.authority.AuthorityContent;
import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.AuthoritySource;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.ExternalAuthority;
import com.naturalist.authority.OnlineSource;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.WebAddress;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.library.CitationAttribution;
import com.naturalist.library.LibraryCommand;
import com.naturalist.textgeneration.TextGenerationService;
import com.naturalist.vision.ToolResult;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class InsectRankDescriberTest {

    private static final AuthoritySource SOURCE = new AuthoritySource("test", "Test Authority");
    private static final AuthorityReference REF =
            new AuthorityReference(SOURCE, WebAddress.of("https://test.example.com/syrphidae"));
    private static final InsectRankName RANK = InsectFamilyName.of("syrphidae");

    private static OnlineSource citation(String slug) {
        return new OnlineSource(CitationName.of(slug), REF, "Fact " + slug, null, null, null);
    }

    private static ExternalAuthority authority(Set<AuthorityReference> refs, List<OnlineSource> citations) {
        return new ExternalAuthority() {
            @Override
            public AuthoritySource source() {
                return SOURCE;
            }

            @Override
            public Set<AuthorityReference> lookup(EntityName subject) {
                return refs;
            }

            @Override
            public AuthorityContent fetchContent(AuthorityReference ref) {
                return new AuthorityContent(ref, "Hover flies.", citations);
            }
        };
    }

    private static final String WRITTEN = """
            {"descriptionPreschool": "A fly.", "descriptionElementary": "e",
             "descriptionSecondary": "s", "descriptionUniversity": "u", "features": ["hovers"]}
            """;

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

    @Test
    void describe_aRankTheAuthorityKnows_writesFromItsContentAndKeepsItsCitations() {
        List<OnlineSource> cited = List.of(citation("fact-a"), citation("fact-b"));
        TextGenerationService writing = (tool, system, user) -> new ToolResult("describe_taxon", WRITTEN);
        InsectRankDescriber describer = new InsectRankDescriber(
                authority(Set.of(REF), cited), writing, recording(new ArrayList<>(), false));

        InsectRankDescriber.DescribedRank described = describer.describe(RANK, "Syrphidae");

        assertThat(described.written().fallback()).isFalse();
        assertThat(described.written().description().preschool()).isEqualTo("A fly.");
        assertThat(described.citations()).containsExactlyElementsOf(cited);
    }

    @Test
    void describe_aRankTheAuthorityDoesNotKnow_isThePlaceholderWithNoCitations() {
        List<String> calls = new ArrayList<String>();
        TextGenerationService never = (tool, system, user) -> {
            calls.add(user);
            return new ToolResult("describe_taxon", WRITTEN);
        };
        InsectRankDescriber describer = new InsectRankDescriber(
                authority(Set.of(), List.of()), never, recording(new ArrayList<>(), false));

        InsectRankDescriber.DescribedRank described = describer.describe(RANK, "Syrphidae");

        assertThat(RankDescriptionWriter.isPlaceholder(described.written().description())).isTrue();
        assertThat(described.written().fallback()).isTrue();
        assertThat(described.citations()).isEmpty();
        assertThat(calls).isEmpty();
    }

    @Test
    void describe_whenTheWriterFallsBack_citesNothing() {
        TextGenerationService failing = (tool, system, user) -> {
            throw new IllegalStateException("model is down");
        };
        InsectRankDescriber describer = new InsectRankDescriber(
                authority(Set.of(REF), List.of(citation("fact-a"))), failing, recording(new ArrayList<>(), false));

        InsectRankDescriber.DescribedRank described = describer.describe(RANK, "Syrphidae");

        assertThat(described.written().fallback()).isTrue();
        assertThat(described.citations()).isEmpty();
    }

    @Test
    void cite_attributesEachCitationToTheRankWithTheFactNote() {
        List<CitationAttribution> received = new ArrayList<CitationAttribution>();
        InsectRankDescriber describer = new InsectRankDescriber(
                authority(Set.of(), List.of()), (tool, system, user) -> new ToolResult("t", WRITTEN),
                recording(received, false));
        List<OnlineSource> cited = List.of(citation("fact-a"), citation("fact-b"));

        describer.cite(RANK, cited);

        assertThat(received).hasSize(2);
        assertThat(received).extracting(CitationAttribution::citation).containsExactlyElementsOf(cited);
        assertThat(received).allSatisfy(attribution -> {
            assertThat(attribution.subject()).isEqualTo(new EntityRef(new InsectsDomain(), (EntityName) RANK));
            assertThat(attribution.note()).isEqualTo(InsectRankDescriber.FACT_NOTE);
        });
    }

    @Test
    void cite_oneFailingAttribution_stillAttributesTheOthers() {
        List<CitationAttribution> received = new ArrayList<CitationAttribution>();
        InsectRankDescriber describer = new InsectRankDescriber(
                authority(Set.of(), List.of()), (tool, system, user) -> new ToolResult("t", WRITTEN),
                recording(received, true));

        describer.cite(RANK, List.of(citation("fact-a"), citation("fact-b")));

        assertThat(received).hasSize(2);
    }
}
