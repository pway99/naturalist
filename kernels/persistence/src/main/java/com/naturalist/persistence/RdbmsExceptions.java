package com.naturalist.persistence;

import com.naturalist.observability.Observer;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;

import java.sql.SQLException;

/** Translates driver/SQLState signals into decisions the adapter maps to domain exceptions. */
public final class RdbmsExceptions {

    private static final Observer observer = Observer.forClass(RdbmsExceptions.class);

    private RdbmsExceptions() {
    }

    private static final String UNIQUE_VIOLATION = "23505"; // Postgres

    /** True if {@code t}'s cause chain carries a SQLState {@code 23505} (unique/PK violation). */
    public static boolean isUniqueViolation(Throwable t) {
        observer.arguments("isUniqueViolation", i -> i
                .notNull(t, "t"))
                .throwWhenInvalid();
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof SQLException sql && UNIQUE_VIOLATION.equals(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }

    /**
     * True if {@code t}'s cause chain carries a unique violation of the constraint or unique index named
     * {@code constraint}. Lets an adapter with more than one unique rule on a table tell its key from the others.
     */
    public static boolean isUniqueViolation(Throwable t, String constraint) {
        observer.arguments("isUniqueViolation", i -> i
                .notNull(t, "t")
                .notBlank(constraint, "constraint"))
                .throwWhenInvalid();
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof PSQLException psql && UNIQUE_VIOLATION.equals(psql.getSQLState())) {
                ServerErrorMessage message = psql.getServerErrorMessage();
                return message != null && constraint.equals(message.getConstraint());
            }
        }
        return false;
    }
}
