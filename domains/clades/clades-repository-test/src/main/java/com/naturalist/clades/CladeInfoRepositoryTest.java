package com.naturalist.clades;

import com.naturalist.RandomValue;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.exception.UniqueConstraintException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link CladeRepository.InfoRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002) and adds {@link CladeRepository.InfoRepository#getByEolNodes}.
 * The EOL page ids below are the real ones the seed places clades on (EOL Dynamic Hierarchy 3.2).
 */
interface CladeInfoRepositoryTest extends EntityRepositoryTest<CladeName, CladeInfo> {

    /** EOL's Rosids: the Rosids bookmark, and the upper boundary of Fabids and Malvids. */
    EolPageId ROSIDS = EolPageId.of("47107717");

    /** EOL's Fabales: a lower boundary of Fabids only. */
    EolPageId FABALES = EolPageId.of("4276");

    /** EOL's Drosophila: the lower boundary of Drosophilinae and the upper of Sophophora. */
    EolPageId DROSOPHILA = EolPageId.of("46807741");

    /** No EOL page has this id, and no clade is placed on it. */
    EolPageId NOT_A_NODE = EolPageId.of("999999999999");

    @Override
    CladeRepository.InfoRepository repository();

    @Override
    default TestEntitySource<CladeName, CladeInfo> source() {
        return db.getNamed(CladeInfoTestEntitySource.class);
    }

    @Override
    default CladeName notFoundName() {
        return TestCladesIdentifiers.Clades.NotFound.name;
    }

    @Override
    default List<CladeName> knownEntityNames() {
        return List.of(
                TestCladesIdentifiers.Clades.Rosids.name,
                TestCladesIdentifiers.Clades.Fabids.name);
    }

    @Override
    default CladeInfo newEntity() {
        return CladeInfo.of(
                CladeName.of("test-clade-xx"),
                "Clade " + RandomValue.string(),
                description(),
                CladeInfo.OnEol.of(randomNode()));
    }

    @Override
    default CladeInfo ghostEntity() {
        return CladeInfo.of(
                CladeName.of("test-ghost-clade-xx"),
                "Clade " + RandomValue.string(),
                description(),
                CladeInfo.OnEol.of(randomNode()));
    }

    @Override
    default CladeInfo modifiedEntity(CladeInfo original) {
        Observer.forClass(CladeInfoRepositoryTest.class)
                .arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return CladeInfo.of(
                original.name(),
                "Clade " + RandomValue.string(),
                description(),
                CladeInfo.BetweenRungs.of(randomNode(), Set.of(randomNode(), randomNode())));
    }

    @Test
    default void getByEolNodes_rejectsNull() {
        assertThatThrownBy(() -> repository().getByEolNodes(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("nodes");
    }

    @Test
    default void getByEolNodes_rejectsNullElement() {
        Set<EolPageId> nodes = new HashSet<>();
        nodes.add(ROSIDS);
        nodes.add(null);
        assertThatThrownBy(() -> repository().getByEolNodes(nodes))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("nodes");
    }

    @Test
    default void getByEolNodes_rejectsBlankNode() {
        assertThatThrownBy(() -> repository().getByEolNodes(Set.of(ROSIDS, EolPageId.of(" "))))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("nodes");
    }

    @Test
    default void getByEolNodes_returnsEmptyForNoNodes() {
        assertThat(repository().getByEolNodes(Set.of())).isEmpty();
    }

    @Test
    default void getByEolNodes_returnsEmptyForUnknownNode() {
        assertThat(repository().getByEolNodes(Set.of(NOT_A_NODE))).isEmpty();
    }

    @Test
    default void getByEolNodes_findsBetweenRungsCladeByLowerBoundary() {
        assertThat(repository().getByEolNodes(Set.of(FABALES)))
                .extracting(CladeInfo::name)
                .containsExactly(TestCladesIdentifiers.Clades.Fabids.name);
    }

    @Test
    default void getByEolNodes_findsBookmarkAndCladesBoundedAboveByIt() {
        assertThat(repository().getByEolNodes(Set.of(ROSIDS)))
                .extracting(CladeInfo::name)
                .containsExactlyInAnyOrder(
                        TestCladesIdentifiers.Clades.Rosids.name,
                        TestCladesIdentifiers.Clades.Fabids.name,
                        TestCladesIdentifiers.Clades.Malvids.name);
    }

    @Test
    default void getByEolNodes_partialMatch_returnsCladesOfKnownNodesOnly() {
        assertThat(repository().getByEolNodes(Set.of(DROSOPHILA, FABALES, NOT_A_NODE)))
                .extracting(CladeInfo::name)
                .containsExactlyInAnyOrder(
                        TestCladesIdentifiers.Clades.Drosophilinae.name,
                        TestCladesIdentifiers.Clades.Sophophora.name,
                        TestCladesIdentifiers.Clades.DrosophilaSensuStricto.name,
                        TestCladesIdentifiers.Clades.Fabids.name);
    }

    /** An update replaces a clade's lower boundaries wholesale: a smaller set reads back exactly. */
    @Test
    default void update_shrinkingLowerSet_leavesNoOldRows() {
        CladeInfo fabids = repository().getByName(TestCladesIdentifiers.Clades.Fabids.name).orElseThrow();
        CladeInfo shrunk = fabids.withPlacement(CladeInfo.BetweenRungs.of(ROSIDS, Set.of(FABALES)));

        repository().update(shrunk);

        assertEntityEquals(repository().getByName(fabids.name()).orElseThrow(), shrunk);
    }

    /** A between-rungs clade that becomes a bookmark keeps no lower boundary: its EOL nodes are its one node only. */
    @Test
    default void update_betweenRungsToBookmark_dropsLowerBoundaries() {
        CladeInfo fabids = repository().getByName(TestCladesIdentifiers.Clades.Fabids.name).orElseThrow();
        CladeInfo bookmark = fabids.withPlacement(CladeInfo.OnEol.of(randomNode()));

        repository().update(bookmark);

        assertEntityEquals(repository().getByName(fabids.name()).orElseThrow(), bookmark);
        assertThat(repository().getByEolNodes(Set.of(FABALES)))
                .extracting(CladeInfo::name)
                .doesNotContain(fabids.name());
    }

    /**
     * One bookmark per EOL node: a new clade on Rosids' node is refused. Nothing is read after a refusal: on Postgres
     * the test's transaction is aborted by then (as in {@code insert_duplicateName_throwsUniqueConstraintException}).
     */
    @Test
    default void insert_bookmarkOnBookmarkedNode_refused() {
        CladeInfo onRosids = newEntity().withPlacement(CladeInfo.OnEol.of(ROSIDS));

        assertThatThrownBy(() -> repository().insert(onRosids))
                .isInstanceOf(UniqueConstraintException.class)
                .hasMessageContaining("eolNode");
    }

    /** One bookmark per EOL node: moving Fabids onto Rosids' node is refused. */
    @Test
    default void update_bookmarkOntoBookmarkedNode_refused() {
        CladeInfo fabids = repository().getByName(TestCladesIdentifiers.Clades.Fabids.name).orElseThrow();

        assertThatThrownBy(() -> repository().update(fabids.withPlacement(CladeInfo.OnEol.of(ROSIDS))))
                .isInstanceOf(UniqueConstraintException.class)
                .hasMessageContaining("eolNode");
    }

    /** The bookmark rule leaves between-rungs clades alone: another clade may sit just below Rosids, as Fabids does. */
    @Test
    default void insert_betweenRungsUnderBookmarkedNode_allowed() {
        CladeInfo belowRosids = newEntity().withPlacement(CladeInfo.BetweenRungs.of(ROSIDS, Set.of(randomNode())));

        repository().insert(belowRosids);

        assertEntityEquals(repository().getByName(belowRosids.name()).orElseThrow(), belowRosids);
    }

    private static EolPageId randomNode() {
        return EolPageId.of(String.valueOf(ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_000_000_000L)));
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }
}
