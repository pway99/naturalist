package com.naturalist.naturalist;

import com.naturalist.account.AccountName;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Constraint;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NaturalistDboTest {

    private static Naturalist sample(String slug, String family, String notes) {
        return new Naturalist(NaturalistName.of(slug), AccountName.of("acct-018f3a2e9b71"),
                "Handle-" + slug, "Given", family,
                NaturalistRole.KEEPER, EcologicalStage.NATURALIST, notes);
    }

    @Test
    void roundTrip_preservesAllFields() {
        Naturalist n = sample("amir-hassan", "Hassan", "some notes");
        assertThat(NaturalistDbo.from(n).toEntity()).usingRecursiveComparison().isEqualTo(n);
    }

    @Test
    void roundTrip_preservesNulls() {
        Naturalist n = sample("flora-mendez", null, null);
        assertThat(NaturalistDbo.from(n).toEntity()).usingRecursiveComparison().isEqualTo(n);
    }

    @Test
    void invariants_flagOverLongName() {
        NaturalistDbo dbo = NaturalistDbo.from(sample("amir-hassan", "Hassan", null));
        dbo.name = "x".repeat(65); // exceeds VARCHAR(64)
        Set<Constraint<?>> violations = Observer.forClass(NaturalistDboTest.class)
                .arguments("invariants_flagOverLongName", i -> i.observable(dbo, "dbo")).violations();
        assertThat(violations).isNotEmpty();
    }

    @Test
    void from_throwsWhenAValueExceedsItsColumnWidth() {
        // The column caps givenName at 100, and the entity declares the same width —
        // from(...) must fail here, one step before the database would truncate/reject.
        Naturalist n = new Naturalist(NaturalistName.of("amir-hassan"), AccountName.of("acct-018f3a2e9b71"),
                "Handle-amir-hassan", "G".repeat(101), null,
                NaturalistRole.KEEPER, EcologicalStage.NATURALIST, null);
        assertThatThrownBy(() -> NaturalistDbo.from(n))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void toEntity_readsABlankStoredFamilyNameAsNull() {
        NaturalistDbo dbo = NaturalistDbo.from(sample("amir-hassan", "Hassan", null));
        dbo.familyName = "   ";

        Naturalist read = dbo.toEntity();

        assertThat(read.familyName()).isNull();
        assertThat(Observer.forClass(NaturalistDboTest.class)
                .arguments("toEntity_readsABlankStoredFamilyNameAsNull", i -> i.observable(read, "read"))
                .violations()).isEmpty();
    }

    @Test
    void from_refusesABlankFamilyName() {
        assertThatThrownBy(() -> NaturalistDbo.from(sample("amir-hassan", "  ", null)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("familyNameNotBlank");
    }
}
