package com.naturalist.observability.constraints;

import com.naturalist.ddd.EntityId;
import com.naturalist.observability.Constraint;

import java.util.Collection;

public interface EntityIdConstraints {

    record EntityIdConstraint<NAME extends EntityId>(
            NAME value,
            String name
    ) implements Constraint<NAME> {

        @Override
        public boolean isValid() {
            return EntityId.isValid(value);
        }

        public EntityIdConstraint<NAME> withName(String name) {
            return new EntityIdConstraint<>(value, name);
        }

        @Override
        public String errorMessage() {
            return IdentifierConstraints.errorMessageFor(value);
        }
    }

    record EntityIdOrNullConstraint<NAME extends EntityId>(
            NAME value,
            String name
    ) implements Constraint<NAME> {

        @Override
        public boolean isValid() {
            return value == null || EntityId.isValid(value);
        }

        public EntityIdOrNullConstraint<NAME> withName(String name) {
            return new EntityIdOrNullConstraint<>(value, name);
        }

        @Override
        public String errorMessage() {
            return value == null ? "" : IdentifierConstraints.errorMessageFor(value);
        }
    }

    record EntityIdCollectionConstraint<ID extends EntityId>(
            Collection<ID> value,
            String name
    ) implements Constraint<Collection<ID>> {

        @Override
        public boolean isValid() {
            if (value == null) {
                return false;
            }
            for (ID id : value) {
                if (!EntityId.isValid(id)) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public EntityIdCollectionConstraint<ID> withName(String name) {
            return new EntityIdCollectionConstraint<>(value, name);
        }
    }
}
