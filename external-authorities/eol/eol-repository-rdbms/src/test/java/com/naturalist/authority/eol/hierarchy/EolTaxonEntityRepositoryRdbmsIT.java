package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.exception.UniqueConstraintException;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The {@link EolTaxonRepositoryTest} behavioral contract re-run against real Postgres, in schema
 * {@code eol_hierarchy}, plus what only a database can do: a parent cycle and a duplicate page id.
 * Requires the standing DB seeded with {@code --only eol}; each test rolls back.
 */
class EolTaxonEntityRepositoryRdbmsIT implements EolTaxonRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public EolHierarchyRepository.TaxonRepository repository() {
        return new EolTaxonEntityRepositoryRdbms(rdbms.mapper(EolTaxonMapper.class));
    }

    /** Stored parents that loop never reach a root: the recursive select stops at depth 200 and the repository refuses. */
    @Test
    void getLineage_parentCycle_isRefused() throws SQLException {
        try (Statement statement = rdbms.connection().createStatement()) {
            statement.execute("UPDATE eol_hierarchy.taxon SET parent_id ="
                    + " (SELECT id FROM eol_hierarchy.taxon WHERE taxon_id = '"
                    + NamedValues.value(TestEolHierarchyIdentifiers.Taxa.ApisMellifera.name) + "')"
                    + " WHERE taxon_id = '" + NamedValues.value(TestEolHierarchyIdentifiers.Taxa.Life.name) + "'");
        }

        assertThatThrownBy(() -> repository().getLineage(TestEolHierarchyIdentifiers.Taxa.ApisMellifera.name))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("lineageWithinLimit");
        assertThatThrownBy(() -> repository().getLineageByPageId(TestEolHierarchyIdentifiers.PageIds.ApisMellifera))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("lineageWithinLimit");
    }

    /** One cycle among the requested lineages refuses the whole batched call. */
    @Test
    void getLineagesByPageIds_parentCycle_isRefused() throws SQLException {
        try (Statement statement = rdbms.connection().createStatement()) {
            statement.execute("UPDATE eol_hierarchy.taxon SET parent_id ="
                    + " (SELECT id FROM eol_hierarchy.taxon WHERE taxon_id = '"
                    + NamedValues.value(TestEolHierarchyIdentifiers.Taxa.ApisMellifera.name) + "')"
                    + " WHERE taxon_id = '" + NamedValues.value(TestEolHierarchyIdentifiers.Taxa.Life.name) + "'");
        }

        assertThatThrownBy(() -> repository().getLineagesByPageIds(Set.of(
                TestEolHierarchyIdentifiers.PageIds.ApisMellifera, TestEolHierarchyIdentifiers.PageIds.Araneae)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("lineageWithinLimit");
    }

    @Test
    void insert_duplicatePageId_throwsUniqueConstraintException() {
        EolTaxon taken = repository().getByPageId(TestEolHierarchyIdentifiers.PageIds.ApisMellifera).orElseThrow();
        EolTaxon duplicate = new EolTaxon(newEntity().name(), newEntity().parent(), "Testus novus", "Testus novus",
                null, EolRank.of("species"), EolPageId.of(NamedValues.value(taken.pageId())), null, newEntity().provenance());

        assertThatThrownBy(() -> repository().insert(duplicate))
                .isInstanceOf(UniqueConstraintException.class)
                .rootCause()
                .isInstanceOfSatisfying(SQLException.class,
                        refused -> assertThat(refused.getSQLState()).isEqualTo("23505"));
    }

    @Test
    void getByPageIds_nullElement_isRefused() {
        Set<EolPageId> withNull = new HashSet<>();
        withNull.add(TestEolHierarchyIdentifiers.PageIds.ApisMellifera);
        withNull.add(null);

        assertThatThrownBy(() -> repository().getByPageIds(withNull))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageIds");
    }

    @Test
    void getByPageIds_invalidElement_isRefused() {
        assertThatThrownBy(() -> repository().getByPageIds(Set.of(EolPageId.of("99999999999999999999"))))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("pageIds");
    }

    @Test
    void getBySearchName_invalidRank_isRefused() {
        assertThatThrownBy(() -> repository().getBySearchName(EolSearchName.of("Morus"), EolRank.of(" ")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("rank");
    }
}
