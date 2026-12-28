package com.naturalist.authority.eol.traits;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What the trait rows refuse before anything is written. */
class EolTraitRowsTest {

    private static final Observer observer = Observer.forClass(EolTraitRowsTest.class);

    @Test
    void aMissingText_isRefused() {
        assertThatThrownBy(() -> EolTraitText.of(null)).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void columnsOfOneKind_areValid_andColumnsOfTwoAreNot() {
        EolTraitValueColumns literal = new EolTraitValueColumns("L", null, null, "nests in trees", null, null, null, null);
        EolTraitValueColumns both = new EolTraitValueColumns("L", null, 344L, "nests in trees", null, null, null, null);

        MethodObserver methodObserver = observer.forMethod("columnsOfOneKind_areValid_andColumnsOfTwoAreNot");
        assertThat(methodObserver.observable(literal, "columns").violations()).isEmpty();
        assertThat(methodObserver.observable(both, "columns").violations()).hasSize(1);
    }
}
