package com.naturalist.taxonomy;

import com.naturalist.ddd.EntityName;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RankCriteriaTest {

    private static final Observer observer = Observer.forClass(RankCriteriaTest.class);

    private static final class GenusName extends EntityName implements RankName {

        private GenusName(String value) {
            super(value);
        }

        @Override
        public LinealRank rank() {
            return LinealRank.GENUS;
        }

        @Override
        protected int maxLength() {
            return 64;
        }
    }

    @Test
    void of_holdsTheTwoStoredColumns() {
        MethodObserver methodObserver = observer.forMethod("of_holdsTheTwoStoredColumns");

        RankCriteria criteria = RankCriteria.of(new GenusName("vanessa"));

        assertThat(criteria).isEqualTo(new RankCriteria("GENUS", "vanessa"));
        assertThat(methodObserver.state(s -> s.criteria(criteria, "criteria")).violationNames()).isEmpty();
    }

    @Test
    void of_refusesAMissingOrMalformedName() {
        assertThatThrownBy(() -> RankCriteria.of(null)).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> RankCriteria.of(new GenusName("Not A Slug")))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void anUnknownRankAndAMissingName_areNamed() {
        MethodObserver methodObserver = observer.forMethod("anUnknownRankAndAMissingName_areNamed");

        assertThat(methodObserver.state(s -> s.criteria(new RankCriteria("TRIBE", null), "criteria"))
                .violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".criteria.rank", ".criteria.name");
    }
}
