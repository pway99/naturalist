package com.naturalist.arachnids;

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

class ArachnidsEntityRefResolverTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    ArachnidsEntityRefResolver resolver;

    @Test
    void domainIsArachnids() {
        assertThat(resolver.domain()).isEqualTo(new ArachnidsDomain());
        assertThat(resolver.domain().value()).isEqualTo("arachnids");
    }

    @Test
    void resolve_arachnidSpecies_answersItsRank() {
        EntityRef resolved = resolver.resolve("arachnids", "SPECIES", "misumena-vatia");

        assertThat(resolved.name()).isEqualTo(ArachnidSpeciesName.of("misumena-vatia"));
        assertThat(resolver.rankOf(resolved)).isEqualTo("SPECIES");
    }

    @Test
    void rankOfReadsTheDiscriminatorOffEachPermit() {
        assertThat(resolver.rankOf(refTo(ArachnidOrderName.of("araneae")))).isEqualTo("ORDER");
        assertThat(resolver.rankOf(refTo(ArachnidFamilyName.of("thomisidae")))).isEqualTo("FAMILY");
        assertThat(resolver.rankOf(refTo(ArachnidGenusName.of("misumena")))).isEqualTo("GENUS");
        assertThat(resolver.rankOf(refTo(ArachnidSpeciesName.of("misumena-vatia")))).isEqualTo("SPECIES");
    }

    @Test
    void resolveRoundTripsThroughTheFlatStoredForm() {
        EntityRef original = refTo(ArachnidSpeciesName.of("misumena-vatia"));

        EntityRef roundTripped = resolver.resolve(
                original.domain().value(), resolver.rankOf(original), NamedValues.value(original.name()));

        assertThat(roundTripped).isEqualTo(original);
    }

    @Test
    void resolveAnswersNullForSubspeciesBecauseArachnidsHasNoSuchRank() {
        assertThat(resolver.resolve("arachnids", "SUBSPECIES", "anything")).isNull();
    }

    @Test
    void resolveAnswersNullForAnotherDomainsSlug() {
        assertThat(resolver.resolve("insects", "ORDER", "lepidoptera")).isNull();
    }

    @Test
    void resolveAnswersNullForAMalformedName() {
        assertThat(resolver.resolve("arachnids", "GENUS", "Not A Slug")).isNull();
    }

    @Test
    void rankOfRejectsANameTypeFromAnotherDomain() {
        EntityRef insectRef = new EntityRef(new ArachnidsDomain(), InsectOrderName.of("lepidoptera"));

        assertThatThrownBy(() -> resolver.rankOf(insectRef))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("[ArachnidsEntityRefResolver.rankOf.isArachnidRankName]");
    }

    private static EntityRef refTo(ArachnidRankName name) {
        return new EntityRef(new ArachnidsDomain(), (EntityName) name);
    }
}
