package com.naturalist.library;

import com.naturalist.authority.CitationName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.NamedValues;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectsDomain;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CitationAssociationJsonTest {

    private final EntityRefResolver resolver = new InsectsEntityRefResolverMock();

    @Test
    void fromEntityFlattensTheSubjectRef() {
        CitationAssociation association = new CitationAssociation(
                CitationAssociationId.of(UUID.fromString("019f0001-a001-7001-8001-a00000000009")),
                CitationName.of("ref-chrysomelidae"),
                new EntityRef(new InsectsDomain(), InsectFamilyName.of("chrysomelidae")),
                "Identified via vision");

        CitationAssociationJson json = CitationAssociationJson.fromEntity(association, resolver);

        assertThat(json.citationName()).isEqualTo("ref-chrysomelidae");
        assertThat(json.subjectDomain()).isEqualTo("insects");
        assertThat(json.subjectRank()).isEqualTo("FAMILY");
        assertThat(json.subjectName()).isEqualTo("chrysomelidae");
        assertThat(json.note()).isEqualTo("Identified via vision");
    }

    @Test
    void toEntityRebuildsTheTypedSubjectRef() {
        CitationAssociation original = new CitationAssociation(
                CitationAssociationId.of(UUID.fromString("019f0001-a001-7001-8001-a00000000009")),
                CitationName.of("ref-chrysomelidae"),
                new EntityRef(new InsectsDomain(), InsectFamilyName.of("chrysomelidae")),
                "Identified via vision");

        CitationAssociation roundTripped = CitationAssociationJson.fromEntity(original, resolver).toEntity(resolver);

        assertThat(roundTripped).isEqualTo(original);
    }

    @Test
    void parseAllReadsTheCatalogFileShape() {
        String json = """
                [ {
                  "id" : "019f0001-a001-7001-8001-a00000000001",
                  "citationName" : "eol-lepidoptera-747",
                  "subjectDomain" : "insects",
                  "subjectRank" : "ORDER",
                  "subjectName" : "lepidoptera",
                  "note" : "EOL order page"
                } ]
                """;

        List<CitationAssociation> entities = CitationAssociationJson.parseAll(json, resolver);

        assertThat(entities).hasSize(1);
        assertThat(NamedValues.value(entities.getFirst().citationName())).isEqualTo("eol-lepidoptera-747");
        assertThat(NamedValues.value(entities.getFirst().subject().name())).isEqualTo("lepidoptera");
    }

    /**
     * The DTO no longer decides which domains are admissible — the resolver does.
     * This pins that: a subject domain the resolver does not know reads as no
     * subject (the resolver counts it), and the association is handed on invalid
     * for its consumer to refuse.
     */
    @Test
    void parseAllReadsASubjectDomainTheResolverDoesNotKnowAsNoSubject() {
        String json = """
                [ {
                  "id" : "019f0001-a001-7001-8001-a00000000002",
                  "citationName" : "ref-aristolochia",
                  "subjectDomain" : "plants",
                  "subjectRank" : "GENUS",
                  "subjectName" : "aristolochia",
                  "note" : null
                } ]
                """;

        List<CitationAssociation> entities = CitationAssociationJson.parseAll(json, resolver);

        assertThat(entities).hasSize(1);
        assertThat(entities.getFirst().subject()).isNull();
    }
}
