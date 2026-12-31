package com.naturalist.insects.lifestage;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.insects.TestInsectsIdentifiers;
import com.naturalist.observability.Observer;
import com.naturalist.observability.Level;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;

/** A stage's row holds its chemistry's description at all four levels, or at none, and only beside a chemistry role. */
class InsectLifeStageDboTest {

    private static final Observer observer = Observer.forClass(InsectLifeStageDboTest.class);

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void aWholeChemistryDescriptionIsValid() {
        assertThat(isNotValid(larva())).isFalse();
    }

    @Test
    void aBlankLevelIsNotWritten() {
        InsectLifeStageDbo row = larva();
        row.chemistryDescriptionSecondary = " ";

        assertThat(isNotValid(row)).isTrue();
    }

    @Test
    void aMissingLevelIsNotWritten() {
        InsectLifeStageDbo row = larva();
        row.chemistryDescriptionSecondary = null;

        assertThat(isNotValid(row)).isTrue();
    }

    @Test
    void aDescriptionWithoutARoleIsNotValid() {
        InsectLifeStageDbo row = larva();
        row.chemistryRole = null;
        row.chemistryNotes = null;

        assertThat(isNotValid(row)).isTrue();
    }

    private InsectLifeStageDbo larva() {
        return InsectLifeStageDbo.from(nte.getNamed(InsectLifeStageTestEntitySource.class)
                .getByName(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.LifeStages.Larva).orElseThrow());
    }

    private static boolean isNotValid(InsectLifeStageDbo row) {
        return observer.state("isNotValid", i -> i.observable(row, "row")).observe(Level.INFO).isNotValid();
    }
}
