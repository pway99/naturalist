package com.naturalist.insects;

import com.naturalist.data.EntityQuery;
import com.naturalist.data.EntityQueryContractTest;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.insects.InsectEntityCollections.SpeciesCollection;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InsectSpeciesQueryImplTest
        implements EntityQueryContractTest<InsectSpeciesName, InsectSpeciesInfo, SpeciesCollection> {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectQuery.SpeciesQuery query;

    @Override
    public EntityQuery<InsectSpeciesName, InsectSpeciesInfo, SpeciesCollection> query() {
        return query;
    }

    @Override
    public InsectSpeciesName notFoundName() {
        return TestInsectsIdentifiers.InsectSpecies.NotFound.name;
    }

    @Override
    public List<InsectSpeciesName> knownEntityNames() {
        return List.of(
                TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name,
                TestInsectsIdentifiers.InsectSpecies.ColiasEurytheme.name,
                TestInsectsIdentifiers.InsectSpecies.HippodamiaConvergens.name);
    }

    @Test
    void forGenusName_rejectsNull() {
        assertThatThrownBy(() -> query.forGenusName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("genusName");
    }

    @Test
    void forFamilyName_rejectsNull() {
        assertThatThrownBy(() -> query.forFamilyName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("familyName");
    }

    @Test
    void forFamilyName_returnsSpeciesWithMatchingFamilyName() {
        SpeciesCollection collection =
                query.forFamilyName(TestInsectsIdentifiers.InsectFamily.Papilionidae.name);

        assertThat(collection.stream())
                .extracting(s -> NamedValues.value(s.name()))
                .contains("battus-philenor");
    }
}
