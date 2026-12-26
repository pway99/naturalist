package com.naturalist.exception;

import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.observability.Constraint;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Observer;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * An exception's constructor never throws: what it threw would hide the failure it was made for. A bad argument is
 * counted, and the exception is built without it.
 */
class ExceptionConstructionTest {

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();

    @BeforeEach
    void bindMeters() {
        Metrics.addRegistry(meters);
    }

    @AfterEach
    void unbindMeters() {
        Metrics.removeRegistry(meters);
    }

    @Test
    void entityNotFound_withoutAnEntity() {
        EntityNotFoundException built = new EntityNotFoundException((Specimen) null);

        assertThat(built).hasMessage("Entity Not Found: no valid entity given");
        assertThat(violations("EntityNotFoundException.keyOf.entity")).isEqualTo(1);
    }

    @Test
    void entityNotFound_namesTheEntity() {
        assertThat(new EntityNotFoundException(new Specimen(SpecimenName.of("red-mite"))))
                .hasMessage("Entity Not Found: red-mite");
    }

    @Test
    void primaryKeyConstraint_withoutAnEntity() {
        PrimaryKeyConstraintException built = new PrimaryKeyConstraintException(null);

        assertThat(built).hasMessage("Duplicate Primary Key: no valid entity given");
        assertThat(violations("PrimaryKeyConstraintException.keyOf.entity")).isEqualTo(1);
    }

    @Test
    void primaryKeyConstraint_namesTheEntity() {
        assertThat(new PrimaryKeyConstraintException(new Specimen(SpecimenName.of("red-mite"))))
                .hasMessage("Duplicate Primary Key: red-mite");
    }

    @Test
    void primaryKeyConstraint_keepsTheDatabasesException() {
        RuntimeException duplicate = new RuntimeException(new SQLException("duplicate key", "23505"));

        PrimaryKeyConstraintException built =
                new PrimaryKeyConstraintException(new Specimen(SpecimenName.of("red-mite")), duplicate);

        assertThat(built).hasMessage("Duplicate Primary Key: red-mite").hasCause(duplicate);
        assertThat(sqlStateCountedFor(built)).isEqualTo("23505");
    }

    @Test
    void foreignKeyConstraint_withoutAnEntity() {
        ForeignKeyConstraintException built = new ForeignKeyConstraintException(null, "zone", "pond");

        assertThat(built).hasMessage("no valid entity given:: zone references unknown pond");
        assertThat(violations("ForeignKeyConstraintException.typeOf.entity")).isEqualTo(1);
    }

    @Test
    void foreignKeyConstraint_namesTheEntitysType() {
        assertThat(new ForeignKeyConstraintException(new Specimen(SpecimenName.of("red-mite")), "zone", "pond"))
                .hasMessage("Specimen:: zone references unknown pond");
    }

    @Test
    void uniqueConstraint_withoutAnEntity() {
        UniqueConstraintException built = new UniqueConstraintException(null, "label", "mite");

        assertThat(built).hasMessage("no valid entity given:: label is not unique: mite");
        assertThat(violations("UniqueConstraintException.typeOf.entity")).isEqualTo(1);
    }

    @Test
    void uniqueConstraint_namesTheEntitysType() {
        assertThat(new UniqueConstraintException(new Specimen(SpecimenName.of("red-mite")), "label", "mite"))
                .hasMessage("Specimen:: label is not unique: mite");
    }

    @Test
    void uniqueConstraint_keepsTheDatabasesException() {
        RuntimeException duplicate = new RuntimeException(new SQLException("duplicate key", "23505"));

        UniqueConstraintException built =
                new UniqueConstraintException(new Specimen(SpecimenName.of("red-mite")), "label", "mite", duplicate);

        assertThat(built).hasMessage("Specimen:: label is not unique: mite").hasCause(duplicate);
        assertThat(sqlStateCountedFor(built)).isEqualTo("23505");
    }

    @Test
    void invariantViolation_leavesOutANullViolation() {
        List<Constraint<?>> violations = new ArrayList<>(absentName());
        violations.add(null);

        InvariantViolationException built = new InvariantViolationException("Specimens.add", violations);

        assertThat(built.violations()).hasSize(1).doesNotContainNull();
        assertThat(built).hasMessageStartingWith("Specimens.add: 1 invariant violation(s)");
        assertThat(violations("InvariantViolationException.present.violations")).isPositive();
    }

    @Test
    void invariantViolation_withoutViolations() {
        InvariantViolationException built = new InvariantViolationException("Specimens.add", null);

        assertThat(built.violations()).isEmpty();
        assertThat(built).hasMessage("Specimens.add: invariant violation");
    }

    @Test
    void invariantViolation_withoutAScope() {
        InvariantViolationException built = new InvariantViolationException(null, absentName());

        assertThat(built.violations()).hasSize(1);
        assertThat(built).hasMessageStartingWith("no scope given: 1 invariant violation(s)");
        assertThat(violations("InvariantViolationException.buildMessage.scope")).isEqualTo(1);
    }

    /** The {@code sqlstate} a catch further up counts when it records {@code failure}. */
    private String sqlStateCountedFor(RuntimeException failure) {
        Observer.forClass(ExceptionConstructionTest.class)
                .noticeError("sqlStateCountedFor", "specimenAdd", failure, Handling.SWALLOWED);
        return meters.get("naturalist.invariant.check")
                .tag("name", "ExceptionConstructionTest.sqlStateCountedFor.specimenAdd")
                .counter().getId().getTag("sqlstate");
    }

    /** The one violation of a check that a missing name fails. */
    private static List<Constraint<?>> absentName() {
        return List.copyOf(Observer.forClass(ExceptionConstructionTest.class)
                .arguments("absentName", i -> i.notNull(null, "name"))
                .violations());
    }

    /** Every violation counted under a name: two constraints that share it count on two meters. */
    private double violations(String name) {
        return meters.find("naturalist.invariant.check").tag("name", name).tag("outcome", "violated").counters().stream()
                .mapToDouble(Counter::count)
                .sum();
    }

    private static final class SpecimenName extends EntityName {

        private SpecimenName(String value) {
            super(value);
        }

        static SpecimenName of(String value) {
            return new SpecimenName(value);
        }

        @Override
        protected int maxLength() {
            return 32;
        }
    }

    private record Specimen(SpecimenName name) implements NamedEntity<SpecimenName> {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i.entityName(name, "name");
        }
    }
}
