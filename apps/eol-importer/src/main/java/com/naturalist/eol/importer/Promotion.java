package com.naturalist.eol.importer;

import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Swaps a loaded release into place and back, each in one transaction. Postgres renames a schema under a brief
 * exclusive lock, so a reader waits milliseconds and then sees the new release whole; mappers name the live schema's
 * tables qualified, and Postgres re-plans a cached statement after the rename.
 *
 * <ul>
 *   <li>{@link #promote()}: {@code live} becomes {@code previous} (when there is a live release) and {@code next}
 *   becomes {@code live}. Refused unless {@code next} holds a finished load (its {@code release} row is written last)
 *   and no {@code previous} is still kept.</li>
 *   <li>{@link #rollback()}: the same renames reversed, {@code live} back to {@code next} and {@code previous} to
 *   {@code live}. Refused without a {@code previous}, or while a {@code next} is waiting.</li>
 *   <li>{@link #dropPrevious()}: drops {@code previous}, once the new release is trusted. Refused without one.</li>
 * </ul>
 * A connection that is given back without a commit is rolled back by the pool, so a refusal changes nothing.
 */
public final class Promotion {

    private static final Observer observer = Observer.forClass(Promotion.class);

    private final DataSource dataSource;
    private final ImportSchemas schemas;

    public Promotion(DataSource dataSource, ImportSchemas schemas) {
        observer.arguments("constructor", i -> i
                .notNull(dataSource, "dataSource")
                .notNull(schemas, "schemas"))
                .throwWhenInvalid();
        this.dataSource = dataSource;
        this.schemas = schemas;
    }

    public void promote() {
        MethodObserver methodObserver = observer.forMethod("promote");
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                boolean nextExists = schemaExists(connection, schemas.next());
                boolean nextLoaded = nextExists && releaseRows(connection, statement, schemas.next()) == 1;
                boolean previousKept = schemaExists(connection, schemas.previous());
                methodObserver.state(s -> s
                        .isTrue(nextExists, "nextExists")
                        .isTrue(nextLoaded, "nextLoaded")
                        .isFalse(previousKept, "noPreviousKept"))
                        .throwWhenInvalid();
                if (schemaExists(connection, schemas.live())) {
                    statement.execute("ALTER SCHEMA " + schemas.live() + " RENAME TO " + schemas.previous());
                }
                statement.execute("ALTER SCHEMA " + schemas.next() + " RENAME TO " + schemas.live());
            }
            connection.commit();
        } catch (SQLException e) {
            methodObserver.noticeError("sqlRename", e, Handling.WRAPPED);
            throw new IllegalStateException("Promoting " + schemas.next() + " failed; nothing was changed", e);
        }
    }

    public void rollback() {
        MethodObserver methodObserver = observer.forMethod("rollback");
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                boolean previousKept = schemaExists(connection, schemas.previous());
                boolean nextWaiting = schemaExists(connection, schemas.next());
                methodObserver.state(s -> s
                        .isTrue(previousKept, "previousKept")
                        .isFalse(nextWaiting, "noNextWaiting"))
                        .throwWhenInvalid();
                if (schemaExists(connection, schemas.live())) {
                    statement.execute("ALTER SCHEMA " + schemas.live() + " RENAME TO " + schemas.next());
                }
                statement.execute("ALTER SCHEMA " + schemas.previous() + " RENAME TO " + schemas.live());
            }
            connection.commit();
        } catch (SQLException e) {
            methodObserver.noticeError("sqlRename", e, Handling.WRAPPED);
            throw new IllegalStateException("Rolling back to " + schemas.previous() + " failed; nothing was changed", e);
        }
    }

    public void dropPrevious() {
        MethodObserver methodObserver = observer.forMethod("dropPrevious");
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            boolean previousKept = schemaExists(connection, schemas.previous());
            methodObserver.state(s -> s
                    .isTrue(previousKept, "previousKept"))
                    .throwWhenInvalid();
            try (Statement statement = connection.createStatement()) {
                statement.execute("DROP SCHEMA " + schemas.previous() + " CASCADE");
            }
            connection.commit();
        } catch (SQLException e) {
            methodObserver.noticeError("sqlDrop", e, Handling.WRAPPED);
            throw new IllegalStateException("Dropping " + schemas.previous() + " failed; nothing was changed", e);
        }
    }

    private static boolean schemaExists(Connection connection, String schema) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT count(*) FROM pg_namespace WHERE nspname = ?")) {
            statement.setString(1, schema);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getLong(1) > 0;
            }
        }
    }

    /** The rows of {@code schema.release}, or 0 when the schema has no such table. */
    private static long releaseRows(Connection connection, Statement statement, String schema) throws SQLException {
        try (PreparedStatement exists = connection.prepareStatement(
                     "SELECT count(*) FROM pg_tables WHERE schemaname = ? AND tablename = 'release'")) {
            exists.setString(1, schema);
            try (ResultSet rows = exists.executeQuery()) {
                rows.next();
                if (rows.getLong(1) == 0) {
                    return 0;
                }
            }
        }
        try (ResultSet rows = statement.executeQuery("SELECT count(*) FROM " + schema + ".release")) {
            rows.next();
            return rows.getLong(1);
        }
    }
}
