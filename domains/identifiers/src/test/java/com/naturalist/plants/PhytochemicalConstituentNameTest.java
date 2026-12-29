package com.naturalist.plants;

import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.plants.phytochemistry.PhytochemicalConstituentName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PhytochemicalConstituentNameTest {

    private static final PlantSpeciesName PIPEVINE = PlantSpeciesName.of("california-pipevine");
    private static final CompoundName ACID = CompoundName.of("aristolochic-acid");

    @Test
    void of_joinsThePlantAndTheCompound() {
        assertThat(PhytochemicalConstituentName.of(PIPEVINE, ACID))
                .isEqualTo(PhytochemicalConstituentName.of("california-pipevine-aristolochic-acid"));
    }

    @Test
    void of_refusesAMissingOrInvalidName() {
        assertThatThrownBy(() -> PhytochemicalConstituentName.of(null, ACID))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("of.plantName");
        assertThatThrownBy(() -> PhytochemicalConstituentName.of(PIPEVINE, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("of.compoundName");
        assertThatThrownBy(() -> PhytochemicalConstituentName.of(PlantSpeciesName.of("Not Kebab"), ACID))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("of.plantName");
    }
}
