package com.naturalist.arachnids;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.taxonomy.TaxonomicFamily;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The family source declares its foreign key to the order source: a family whose
 * {@code orderName} has no order is refused, so a write-ordering mistake shows up here
 * rather than only against the real database.
 */
class ArachnidFamilyTestEntitySourceForeignKeyTest {

    @RegisterExtension
    private final NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void insertingAFamilyWhoseOrderIsNotCatalogued_isRefused() {
        ArachnidFamilyTestEntitySource source = nte.getNamed(ArachnidFamilyTestEntitySource.class);
        ArachnidFamily orphan = new ArachnidFamily(
                ArachnidFamilyName.of("orphan-idae"),
                TestArachnidsIdentifiers.ArachnidOrders.NotFound.name,
                TaxonomicFamily.of("Orphanidae"),
                new Description("a", "b", "c", "d"),
                Set.of(),
                HuntingStrategy.AMBUSH,
                null, null);

        assertThatThrownBy(() -> source.insert(orphan))
                .isInstanceOf(ForeignKeyConstraintException.class)
                .hasMessageContaining("orderName");
    }
}
