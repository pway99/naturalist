package com.naturalist.catalog;

import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.plants.TestPlantsIdentifiers;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EntityRefCriteriaTest {

    private static final Observer observer = Observer.forClass(EntityRefCriteriaTest.class);

    private static final EntityRef PIPEVINE =
            new EntityRef(new Plants(), TestPlantsIdentifiers.Plants.CaliforniaPipevine.name);

    private record Plants() implements DomainId {
        @Override
        public String value() {
            return "plants";
        }
    }

    @Test
    void of_holdsTheThreeStoredColumns() {
        MethodObserver methodObserver = observer.forMethod("of_holdsTheThreeStoredColumns");

        EntityRefCriteria criteria = EntityRefCriteria.of(PIPEVINE, "SPECIES");

        assertThat(criteria).isEqualTo(new EntityRefCriteria("plants", "SPECIES",
                NamedValues.value(TestPlantsIdentifiers.Plants.CaliforniaPipevine.name)));
        assertThat(methodObserver.state(s -> s.criteria(criteria, "criteria")).violationNames()).isEmpty();
    }

    @Test
    void of_refusesAMissingReferenceOrRank() {
        assertThatThrownBy(() -> EntityRefCriteria.of(null, "SPECIES")).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> EntityRefCriteria.of(PIPEVINE, " ")).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void everyMissingColumn_isNamed() {
        MethodObserver methodObserver = observer.forMethod("everyMissingColumn_isNamed");

        assertThat(methodObserver.state(s -> s.criteria(new EntityRefCriteria(null, null, null), "criteria"))
                .violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".criteria.domain", ".criteria.rank", ".criteria.name");
    }
}
