package com.naturalist.authority.eol.hierarchy;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.ForeignKeyConstraintException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A synonym whose accepted taxon is not in the file is refused. */
class EolSynonymTestEntitySourceForeignKeyTest {

    @RegisterExtension
    private final NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void insertingASynonymWhoseAcceptedTaxonIsNotCatalogued_isRefused() {
        EolSynonymTestEntitySource source = nte.getNamed(EolSynonymTestEntitySource.class);
        EolSynonym orphan = new EolSynonym(
                EolSynonymName.of("syn-999999999998"),
                TestEolHierarchyIdentifiers.Taxa.NotFound.name,
                "Loosus synonymus",
                "Loosus synonymus",
                null,
                EolRank.of("species"),
                new EolProvenance("patch3.2", "patch3:999999999998", null));

        assertThatThrownBy(() -> source.insert(orphan))
                .isInstanceOf(ForeignKeyConstraintException.class)
                .hasMessageContaining("acceptedTaxon");
    }
}
