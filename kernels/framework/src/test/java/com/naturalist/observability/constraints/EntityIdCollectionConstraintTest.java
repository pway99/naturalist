package com.naturalist.observability.constraints;

import com.naturalist.ddd.EntityId;
import com.naturalist.observability.constraints.EntityIdConstraints.EntityIdCollectionConstraint;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class EntityIdCollectionConstraintTest {

    private static final ThingId VERSION_SEVEN = new ThingId(UUID.fromString("01890a5d-ac96-774b-bcce-b302099a8057"));
    private static final ThingId VERSION_FOUR = new ThingId(UUID.fromString("123e4567-e89b-42d3-a456-426614174000"));

    @Test
    void validIds_andNoIds_areValid() {
        assertThat(isValid(List.of(VERSION_SEVEN))).isTrue();
        assertThat(isValid(List.of())).isTrue();
    }

    @Test
    void aMissingCollection_isInvalid() {
        assertThat(isValid(null)).isFalse();
    }

    @Test
    void aMissingId_isInvalid() {
        assertThat(isValid(Arrays.asList(VERSION_SEVEN, null))).isFalse();
    }

    @Test
    void oneInvalidId_isInvalid() {
        assertThat(isValid(List.of(VERSION_SEVEN, VERSION_FOUR))).isFalse();
    }

    private static boolean isValid(Collection<ThingId> ids) {
        return new EntityIdCollectionConstraint<>(ids, "ids").isValid();
    }

    private static final class ThingId extends EntityId {
        private ThingId(UUID value) {
            super(value);
        }
    }
}
