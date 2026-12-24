package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.AuthorityContent;
import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.Eol;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.EolRankEntityCollections.RankFactsCollection;
import com.naturalist.authority.eol.EolRankFacts;
import com.naturalist.authority.eol.EolRankSource;
import com.naturalist.authority.eol.hierarchy.TestEolHierarchyIdentifiers.PageIds;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.WebAddress;
import com.naturalist.ddd.EntityName;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EolHierarchyAuthorityTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    EolHierarchyAuthority authority;

    @Wired
    EolRankSource rankSource;

    @Test
    void lookup_aFamilyEolKnows_citesItsPage() {
        Set<AuthorityReference> found = authority.lookup(new SubjectName("drosophilidae"));

        assertThat(found).containsExactly(new AuthorityReference(Eol.SOURCE, Eol.deepLink(EolPageId.of("462"))));
    }

    @Test
    void lookup_aSpeciesSlug_isMatchedAsItsBinomial() {
        Set<AuthorityReference> found = authority.lookup(new SubjectName("apis-mellifera"));

        assertThat(found).containsExactly(new AuthorityReference(Eol.SOURCE, Eol.deepLink(PageIds.ApisMellifera)));
    }

    @Test
    void lookup_aSynonym_citesItsAcceptedTaxon() {
        Set<AuthorityReference> found = authority.lookup(new SubjectName("animalia"));

        assertThat(found).containsExactly(new AuthorityReference(Eol.SOURCE, Eol.deepLink(PageIds.Metazoa)));
    }

    @Test
    void lookup_aHomonym_citesNothing() {
        // Morus is both the mulberry genus and the gannet genus: the name alone cannot say which page is meant
        assertThat(authority.lookup(new SubjectName("morus"))).isEmpty();
    }

    @Test
    void lookup_aNameEolDoesNotKnow_citesNothing() {
        assertThat(authority.lookup(new SubjectName("unobtainiidae"))).isEmpty();
    }

    @Test
    void lookup_null_isRefused() {
        assertThatThrownBy(() -> authority.lookup(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("subject");
    }

    @Test
    void fetchContent_anEolPage_namesTheTaxonItsRankAndItsLineage() {
        AuthorityReference ref = new AuthorityReference(Eol.SOURCE, Eol.deepLink(PageIds.ApisMellifera));

        AuthorityContent content = authority.fetchContent(ref);

        assertThat(content.reference()).isEqualTo(ref);
        assertThat(content.content())
                .contains("Apis mellifera")
                .contains("species")
                .contains("Hymenoptera")
                .doesNotContain("placeholder");
    }

    @Test
    void fetchContent_anEolPageWithFacts_carriesTheirCitations() {
        AuthorityReference ref = new AuthorityReference(Eol.SOURCE, Eol.deepLink(PageIds.ApisMellifera));
        EolRankFacts facts = rankSource.factsFor(PageIds.ApisMellifera).orElseThrow();

        AuthorityContent content = authority.fetchContent(ref);

        assertThat(content.citations()).isEqualTo(facts.citations());
        assertThat(content.content()).isEqualTo(facts.text());
    }

    @Test
    void fetchContent_aLinkThatIsNotAnEolPage_isRefused() {
        AuthorityReference ref = new AuthorityReference(Eol.SOURCE, WebAddress.of("https://en.wikipedia.org/wiki/Apis"));

        assertThatThrownBy(() -> authority.fetchContent(ref))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("eolPage");
    }

    @Test
    void fetchContent_aPageNotInTheHierarchy_isRefused() {
        AuthorityReference ref = new AuthorityReference(Eol.SOURCE, Eol.deepLink(EolPageId.of("999999999")));

        assertThatThrownBy(() -> authority.fetchContent(ref))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageFound");
    }

    /** A catalogue rank's slug, as a domain hands it to the authority. */
    private static final class SubjectName extends EntityName {

        SubjectName(String value) {
            super(value);
        }

        @Override
        protected int maxLength() {
            return 96;
        }
    }

    @Test
    void fetchContent_aCitationThatBreaksItsRules_doesNotCostTheContent() {
        OnlineSource untitled = Eol.citation(CitationName.of("eol-fact-untitled"), PageIds.ApisMellifera, "", null,
                null, null);
        EolHierarchyAuthority overAnUntitledFact = new EolHierarchyAuthority(nte.get(EolHierarchyQuery.class),
                pages -> RankFactsCollection.of(List.of(
                        new EolRankFacts(PageIds.ApisMellifera, "Lives in hives.", List.of(untitled)))));

        AuthorityContent content = overAnUntitledFact.fetchContent(
                new AuthorityReference(Eol.SOURCE, Eol.deepLink(PageIds.ApisMellifera)));

        assertThat(content.content()).isEqualTo("Lives in hives.");
        assertThat(content.citations()).as("whoever cites them checks each").containsExactly(untitled);
    }
}
