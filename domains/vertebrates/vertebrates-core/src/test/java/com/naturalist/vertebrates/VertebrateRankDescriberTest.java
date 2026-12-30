package com.naturalist.vertebrates;

import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.AuthoritySource;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.EolRankSource;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.WebAddress;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.library.CitationAssociation;
import com.naturalist.library.CitationAssociationQuery;
import com.naturalist.library.LibraryCommand;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class VertebrateRankDescriberTest {

    private static final VertebrateFamilyName FAMILY = VertebrateFamilyName.of("corvidae");
    private static final AuthorityReference REF = new AuthorityReference(
            new AuthoritySource("test", "Test Authority"), WebAddress.of("https://test.example.com/corvidae"));

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void cite_anInvalidCitation_isCountedAndLeftOut_andTheOthersAreAttributed() {
        OnlineSource untitled = new OnlineSource(CitationName.of("fact-a"), REF, "", null, null, null);
        OnlineSource kept = new OnlineSource(CitationName.of("fact-b"), REF, "Fact b", null, null, null);
        VertebrateRankDescriber describer = new VertebrateRankDescriber(nte.get(EolHierarchyQuery.class),
                nte.get(EolRankSource.class), nte.get(LibraryCommand.class), nte.get(RankDescriptionWriter.class));

        describer.cite(FAMILY, List.of(untitled, kept));

        List<CitationAssociation> associations = nte.get(CitationAssociationQuery.class)
                .findBySubject(new EntityRef(new VertebratesDomain(), FAMILY)).stream().toList();
        assertThat(associations).extracting(CitationAssociation::citationName).contains(kept.name())
                .doesNotContain(untitled.name());
        assertThat(nte.counts().violations("VertebrateRankDescriber.cite.citation.title")).hasSize(1);
        assertThat(nte.counts().violations("VertebrateRankDescriber.cite.citationAttribute")).isEmpty();
    }
}
