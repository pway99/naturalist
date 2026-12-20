package com.naturalist.library;

import com.naturalist.authority.CitationName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.insects.InsectOrderName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.ddd.NamedValues;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class CitationAssociationRepositoryMockTest implements CitationAssociationEntityRepositoryTest {
    @Override
    public CitationAssociationRepository repository() {
        return new CitationAssociationRepositoryMock(db);
    }

    /**
     * {@code CitationAssociation}'s key is a freshly-minted {@code CitationAssociationId}
     * on every call site that builds one (see {@code CitationAttributionTransaction}), so
     * its real identity for dedup purposes is the {@code citationName+subject} unique
     * constraint declared by {@link CitationAssociationTestEntitySource}, not the id.
     * {@link com.naturalist.data.EntityRepository#save} must resolve that: a second save colliding only on
     * the unique constraint updates the existing row in place -- same id, new note --
     * rather than throwing {@code UniqueConstraintException} or silently creating a
     * second row for the same {@code (citationName, subject)} pair.
     */
    @Test
    void save_uniqueConstraintMatch_updatesExistingRowInsteadOfInsertingADuplicate() {
        CitationName citationName = CitationName.of("eol-battus-philenor-130502");
        EntityRef subject = new EntityRef(new InsectsDomain(), InsectOrderName.of("unobtainium-save-target"));

        CitationAssociation first = new CitationAssociation(
                CitationAssociationId.create(), citationName, subject, "first note");
        repository().save(first);

        CitationAssociation second = new CitationAssociation(
                CitationAssociationId.create(), citationName, subject, "second note");
        repository().save(second);

        List<CitationAssociation> stored = repository().getBySubject(subject);
        assertThat(stored).hasSize(1);
        assertThat(stored.getFirst().note()).isEqualTo("second note");
        assertThat(stored.getFirst().id()).isEqualTo(first.id());
    }

    /**
     * An EOL page cites the taxon it is about, never an ancestor: a seeded citation named
     * {@code eol-<slug>-<page>} attaches to the entry named {@code <slug>}. The honeybee's
     * species page once sat on the order Hymenoptera, and the swallowtail's on its family
     * (Pat, 2026-12-17: a rank links only to its own EOL page).
     */
    @Test
    void seededEolCitations_attachToTheTaxonTheyName() {
        Pattern eolPage = Pattern.compile("eol-(.+)-\\d+");

        List<String> misplaced = source().entityStream()
                .filter(association -> {
                    Matcher page = eolPage.matcher(NamedValues.value(association.citationName()));
                    return page.matches() && !page.group(1).equals(NamedValues.value(association.subject().name()));
                })
                .map(association -> NamedValues.value(association.citationName()) + " on "
                        + NamedValues.value(association.subject().name()))
                .toList();

        assertThat(misplaced).isEmpty();
    }
}
