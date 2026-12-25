package com.naturalist.ecology.journal;

import com.naturalist.ecology.StoryId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.lang.reflect.Proxy;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A link insert that fails after the existence check passed (the linked entry went in between), which the standing
 * database cannot be made to do: the mapper is a stand-in whose link insert throws. No database is needed.
 */
class EcologyStoryTransactionTest {

    private static final String LINK_INSERT = "EcologyStoryTransaction.insertLinks.sqlInsertSighting";

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void insert_linkedEntryGoneSinceTheCheck_isAForeignKeyRefusal_thatKeepsTheDatabasesException() {
        RuntimeException gone = new RuntimeException(new SQLException("violates foreign key", "23503"));

        assertThatThrownBy(() -> new EcologyStoryTransaction(failingLinks(gone)).insert(story()))
                .isInstanceOf(ForeignKeyConstraintException.class)
                .hasCause(gone);

        assertThat(counts.violations(LINK_INSERT)).singleElement()
                .satisfies(count -> assertThat(count.handling()).isEqualTo("wrapped"));
    }

    @Test
    void insert_linkInsertFailsOtherwise_isRethrown() {
        RuntimeException down = new RuntimeException(new SQLException("connection lost", "08006"));

        assertThatThrownBy(() -> new EcologyStoryTransaction(failingLinks(down)).insert(story())).isSameAs(down);

        assertThat(counts.violations(LINK_INSERT)).singleElement()
                .satisfies(count -> assertThat(count.handling()).isEqualTo("rethrown"));
    }

    private static Story story() {
        return new Story(StoryId.create(), TestEcologyIdentifiers.Naturalists.Patrick.name, "A new story",
                "Synthetic test entry.", List.of(TestEcologyIdentifiers.Sightings.EggLaying.id), List.of(),
                Instant.parse("2026-04-20T12:00:00Z"));
    }

    /** A mapper that knows every linked sighting, then fails its link insert with {@code failure}. */
    private static EcologyStoryMapper failingLinks(RuntimeException failure) {
        return (EcologyStoryMapper) Proxy.newProxyInstance(EcologyStoryMapper.class.getClassLoader(),
                new Class<?>[]{EcologyStoryMapper.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "selectExistingSightingIds" -> List.copyOf((Collection<?>) args[0]);
                    case "insert" -> method.getReturnType() == void.class ? null : 1;
                    case "insertSighting" -> throw failure;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
