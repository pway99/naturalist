package com.naturalist.authority.eol.hierarchy;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.ForeignKeyConstraintException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A taxon whose parent is not in the file is refused, so write-ordering mistakes show here rather than in Postgres. */
class EolTaxonTestEntitySourceForeignKeyTest {

    @RegisterExtension
    private final NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void insertingATaxonWhoseParentIsNotCatalogued_isRefused() {
        EolTaxonTestEntitySource source = nte.getNamed(EolTaxonTestEntitySource.class);
        EolTaxon orphan = new EolTaxon(
                EolTaxonName.of("eol-999999999998"),
                TestEolHierarchyIdentifiers.Taxa.NotFound.name,
                "Orphanus solus",
                "Orphanus solus",
                null,
                EolRank.of("species"),
                null,
                null,
                new EolProvenance("patch3.2", "patch3:999999999998", null));

        assertThatThrownBy(() -> source.insert(orphan))
                .isInstanceOf(ForeignKeyConstraintException.class)
                .hasMessageContaining("parent");
    }
}
