package com.naturalist.chemistry.compound;

import com.naturalist.RandomValue;
import com.naturalist.chemistry.compound.role.FunctionalRole;
import com.naturalist.chemistry.compound.structure.StructuralType;
import com.naturalist.chemistry.element.PeriodicElement;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

/**
 * The {@link CompoundEntityRepositoryTest} behavioral contract re-run against real Postgres —
 * exercises the aggregate assembly (parent + child tables) and the delete-and-reinsert update
 * path. Requires the seeded standing DB; each test rolls back.
 */
class CompoundEntityRepositoryRdbmsIT implements CompoundEntityRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public CompoundRepository.CompoundEntityRepository repository() {
        return new CompoundEntityRepositoryRdbms(rdbms.mapper(CompoundMapper.class),
                new CompoundTransaction(rdbms.mapper(CompoundMapper.class)));
    }

    /**
     * Every sized free-text column holds a value at the entity's maximum length: the DDL width is at
     * least the width {@link Compound}, {@link CompoundClassification} and {@link CompoundName} publish. Runs in
     * the extension's rolled-back transaction.
     */
    @Test
    void insert_valuesAtTheMaximumLength_readsBack() {
        Compound widest = new Compound(
                CompoundName.of(atLength(CompoundName.MAX_LENGTH)),
                atLength(Compound.MAX_COMMON_NAME_LENGTH),
                new CompoundClassification(
                        atLength(CompoundClassification.MAX_FORMULA_LENGTH),
                        null,
                        PhCharacter.NEUTRAL,
                        ChemicalNature.ORGANIC,
                        PhysicalForm.COMPLEX,
                        new StructuralType.OtherOrganic(),
                        Set.of(new FunctionalRole.Chelator()),
                        Set.of(PeriodicElement.P)),
                new SolubilityProfile(
                        Solubility.of(BigDecimal.ONE),
                        SolubilityProfile.SolubilityCategory.INSOLUBLE,
                        BigDecimal.ONE,
                        RandomValue.string()),
                new BioavailabilityProfile(
                        BioavailabilityProfile.AbsorptionPathway.FOLIAR_BOTH,
                        BigDecimal.ONE,
                        true, true, true,
                        RandomValue.string()),
                null,
                null,
                false,
                false,
                Map.of(atLength(Compound.MAX_PROPERTY_KEY_LENGTH), RandomValue.string()));

        repository().insert(widest);

        assertEntityEquals(repository().getByName(widest.name()).orElseThrow(), widest);
    }

    /** A unique value of exactly {@code length} characters. */
    private static String atLength(Integer length) {
        String unique = RandomValue.string();
        return unique.length() >= length
                ? unique.substring(0, length)
                : unique + "a".repeat(length - unique.length());
    }
}
