package com.naturalist.clades;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import com.naturalist.persistence.test.RdbmsDataSource;
import org.apache.ibatis.session.SqlSession;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;

/**
 * The clade tables of the rdbms ITs, in a scratch Postgres schema of their own. Until Part 2b of the clades redesign
 * puts clades into the deployment schema (and so into the standing test database), an IT builds and seeds this schema
 * from {@code schema/clades.sql} and the JSON seed before its class, puts it first on each test's {@code search_path}
 * with {@code SET LOCAL} (so it ends with the test's rolled-back transaction), and drops it after. The standing
 * database is never changed.
 */
final class CladesScratchSchema {

    static final String NAME = "clades_it";

    private CladesScratchSchema() {
    }

    /** Builds the schema and seeds both tables from {@code db}'s clades and references, committed. */
    static void buildAndSeed(NaturalistDatabase db) throws Exception {
        try (Connection c = RdbmsDataSource.shared().getConnection()) {
            c.setAutoCommit(true);
            exec(c, "DROP SCHEMA IF EXISTS " + NAME + " CASCADE");
            exec(c, "CREATE SCHEMA " + NAME);
        }
        try (SqlSession session = MyBatisSupport
                     .sessionFactory(RdbmsDataSource.shared(), CladeInfoMapper.class, CladeReferenceMapper.class)
                     .openSession(false)) {
            Connection c = session.getConnection();
            use(c);
            for (String statement : ddl().split(";")) {
                if (!statement.isBlank()) exec(c, statement);
            }
            CladeInfoMapper infoMapper = session.getMapper(CladeInfoMapper.class);
            CladeInfoEntityRepositoryRdbms infos =
                    new CladeInfoEntityRepositoryRdbms(infoMapper, new CladeInfoTransaction(infoMapper));
            CladeReferenceEntityRepositoryRdbms references =
                    new CladeReferenceEntityRepositoryRdbms(session.getMapper(CladeReferenceMapper.class));
            db.getNamed(CladeInfoTestEntitySource.class).entityStream().forEach(infos::insert);
            db.getNamed(CladeReferenceTestEntitySource.class).entityStream().forEach(references::insert);
            session.commit(true);
        }
    }

    static void drop() throws Exception {
        try (Connection c = RdbmsDataSource.shared().getConnection()) {
            c.setAutoCommit(true);
            exec(c, "DROP SCHEMA IF EXISTS " + NAME + " CASCADE");
        }
    }

    /** Puts the schema first on {@code c}'s path until its transaction ends. */
    static void use(Connection c) throws Exception {
        exec(c, "SET LOCAL search_path TO " + NAME);
    }

    private static String ddl() throws Exception {
        try (InputStream in = CladesScratchSchema.class.getClassLoader().getResourceAsStream("schema/clades.sql")) {
            if (in == null) throw new IllegalStateException("missing resource schema/clades.sql");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void exec(Connection c, String sql) throws Exception {
        try (Statement s = c.createStatement()) {
            s.execute(sql);
        }
    }
}
