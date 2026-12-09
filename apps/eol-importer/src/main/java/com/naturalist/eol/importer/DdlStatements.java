package com.naturalist.eol.importer;

import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The statements of a schema file on the classpath ({@code schema/eol.sql}, {@code schema/eol-traits.sql}) as an
 * import runs them: without their leading comments, and without the file's {@code DROP}s, since {@code next} is always
 * a fresh schema. They name tables unqualified, so they run with {@code search_path} set to {@code next}. An import
 * creates the tables first and the indexes after the rows are in.
 */
public final class DdlStatements {

    private static final Observer observer = Observer.forClass(DdlStatements.class);

    private DdlStatements() {
    }

    public static List<String> of(String resource) {
        MethodObserver methodObserver = observer.forMethod("of");
        methodObserver.arguments(i -> i
                .notBlank(resource, "resource"))
                .throwWhenInvalid();
        String sql;
        try (InputStream in = DdlStatements.class.getClassLoader().getResourceAsStream(resource)) {
            methodObserver.state(s -> s
                    .notNull(in, "ddlOnClasspath"))
                    .throwWhenInvalid();
            sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            methodObserver.noticeError("resourceRead", e, Handling.WRAPPED);
            throw new UncheckedIOException("Cannot read " + resource, e);
        }
        return Arrays.stream(sql.split(";"))
                .map(DdlStatements::withoutLeadingComments)
                .filter(ddl -> !ddl.isEmpty())
                .filter(ddl -> !ddl.toUpperCase(Locale.ROOT).startsWith("DROP "))
                .toList();
    }

    public static boolean isIndex(String ddl) {
        String upper = ddl.toUpperCase(Locale.ROOT);
        return upper.startsWith("CREATE INDEX ") || upper.startsWith("CREATE UNIQUE INDEX ");
    }

    public static boolean isUnique(String ddl) {
        return ddl.toUpperCase(Locale.ROOT).startsWith("CREATE UNIQUE INDEX ");
    }

    private static String withoutLeadingComments(String statement) {
        String remaining = statement.strip();
        while (remaining.startsWith("--")) {
            int lineEnd = remaining.indexOf('\n');
            remaining = lineEnd < 0 ? "" : remaining.substring(lineEnd + 1).strip();
        }
        return remaining;
    }
}
