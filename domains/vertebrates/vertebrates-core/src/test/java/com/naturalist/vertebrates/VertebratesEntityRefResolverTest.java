package com.naturalist.vertebrates;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.insects.InsectOrderName;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VertebratesEntityRefResolverTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    VertebratesEntityRefResolver resolver;

    @Test
    void domainIsVertebrates() {
        assertThat(resolver.domain()).isEqualTo(new VertebratesDomain());
        assertThat(resolver.domain().value()).isEqualTo("vertebrates");
    }

    @Test
    void resolve_vertebrateSpecies_answersItsRank() {
        EntityRef resolved = resolver.resolve("vertebrates", "SPECIES", "calypte-anna");

        assertThat(resolved.name()).isEqualTo(VertebrateSpeciesName.of("calypte-anna"));
        assertThat(resolver.rankOf(resolved)).isEqualTo("SPECIES");
    }

    @Test
    void rankOfReadsTheDiscriminatorOffEachPermit() {
        assertThat(resolver.rankOf(refTo(VertebrateOrderName.of("apodiformes")))).isEqualTo("ORDER");
        assertThat(resolver.rankOf(refTo(VertebrateFamilyName.of("trochilidae")))).isEqualTo("FAMILY");
        assertThat(resolver.rankOf(refTo(VertebrateGenusName.of("calypte")))).isEqualTo("GENUS");
        assertThat(resolver.rankOf(refTo(VertebrateSpeciesName.of("calypte-anna")))).isEqualTo("SPECIES");
    }

    @Test
    void resolveRoundTripsThroughTheFlatStoredForm() {
        EntityRef original = refTo(VertebrateSpeciesName.of("calypte-anna"));

        EntityRef roundTripped = resolver.resolve(
                original.domain().value(), resolver.rankOf(original), NamedValues.value(original.name()));

        assertThat(roundTripped).isEqualTo(original);
    }

    @Test
    void resolveAnswersNullForSubspeciesBecauseVertebratesHasNoSuchRank() {
        assertThat(resolver.resolve("vertebrates", "SUBSPECIES", "anything")).isNull();
    }

    @Test
    void resolveAnswersNullForAnotherDomainsSlug() {
        assertThat(resolver.resolve("insects", "ORDER", "lepidoptera")).isNull();
    }

    @Test
    void resolveAnswersNullForAMalformedName() {
        assertThat(resolver.resolve("vertebrates", "GENUS", "Not A Slug")).isNull();
    }

    @Test
    void rankOfRejectsANameTypeFromAnotherDomain() {
        EntityRef insectRef = new EntityRef(new VertebratesDomain(), InsectOrderName.of("lepidoptera"));

        assertThatThrownBy(() -> resolver.rankOf(insectRef))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("[VertebratesEntityRefResolver.rankOf.isVertebrateRankName]");
    }

    private static EntityRef refTo(VertebrateRankName name) {
        return new EntityRef(new VertebratesDomain(), (EntityName) name);
    }
}
