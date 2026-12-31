package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.test.RdbmsTestExtension;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What the trait tables do that the contract cannot see: texts in tables of their own, measurement and page values
 * in their columns, people as link rows, metadata in order, and a stored row whose value kind does not match its
 * columns. Requires the standing DB seeded with {@code --only eol}; each test rolls back.
 */
class EolTraitStorageIT {

    private static final String PALEOBIOLOGY_CITATION = "The Paleobiology Database, https://paleobiodb.org";
    private static final EolTraitName ANTHOPHILA_FIRST_APPEARANCE = EolTraitName.of("041c7aaf9053f8821c03c2e577e8439d");
    private static final EolTermUri SAMPLE_PERSON = EolTermUri.of("https://orcid.org/0000-0002-2908-3327");
    private static final EolTermUri MILLIMETRE = EolTermUri.of("http://purl.obolibrary.org/obo/UO_0000016");
    private static final EolTermUri CENTIMETRE = EolTermUri.of("http://purl.obolibrary.org/obo/UO_0000015");

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private EolTraitEntityRepositoryRdbms repository() {
        return new EolTraitEntityRepositoryRdbms(rdbms.mapper(EolTraitMapper.class),
                rdbms.mapper(EolTraitTextMapper.class));
    }

    /** As the importer stores it: one citation row that two records point at. Reads cannot tell it from two rows. */
    @Test
    void twoTraitsSharingACitation_readBackTheSameText() throws SQLException {
        EolTraitName first = TestEolTraitIdentifiers.Traits.ApisFirstAppearance.name;
        execute("UPDATE eol_traits.trait SET citation_id = (SELECT citation_id FROM eol_traits.trait WHERE trait_pk = '"
                + NamedValues.value(first) + "') WHERE trait_pk = '" + NamedValues.value(ANTHOPHILA_FIRST_APPEARANCE) + "'");
        assertThat(longs("SELECT count(DISTINCT citation_id) FROM eol_traits.trait WHERE trait_pk IN ('"
                + NamedValues.value(first) + "', '" + NamedValues.value(ANTHOPHILA_FIRST_APPEARANCE) + "')"))
                .containsExactly(1L);

        List<EolTrait> read = repository().getByEntityNameSet(Set.of(first, ANTHOPHILA_FIRST_APPEARANCE));

        assertThat(read).extracting(EolTrait::citation).containsExactly(PALEOBIOLOGY_CITATION, PALEOBIOLOGY_CITATION);
    }

    /** The repository write path stores each record's citation in a row of its own; the text reads back the same. */
    @Test
    void twoTraitsWrittenWithOneCitation_readBackTheSameText() throws SQLException {
        EolTrait one = trait("R999-PK900000011", measurement(), List.of());
        EolTrait two = trait("R999-PK900000012", measurement(), List.of());

        repository().insert(one);
        repository().insert(two);

        assertThat(repository().getByEntityNameSet(Set.of(one.name(), two.name())))
                .extracting(EolTrait::citation).containsExactly("Test citation, not EOL data", "Test citation, not EOL data");
        assertThat(longs("SELECT count(DISTINCT citation_id) FROM eol_traits.trait WHERE trait_pk IN ('"
                + NamedValues.value(one.name()) + "', '" + NamedValues.value(two.name()) + "')")).containsExactly(2L);
    }

    @Test
    void measurementTrait_roundTripsUnitsAndNormal() throws SQLException {
        EolTrait written = trait("R999-PK900000013", measurement(), List.of());

        repository().insert(written);

        EolTrait read = repository().getByName(written.name()).orElseThrow();
        assertThat(read.value()).isEqualTo(measurement());
        assertThat(read).usingRecursiveComparison().isEqualTo(written);
        assertThat(strings("SELECT t.value_kind || ' ' || t.measurement || ' ' || u.uri || ' ' || t.normal_measurement"
                + " || ' ' || n.uri FROM eol_traits.trait t JOIN eol_traits.term u ON u.id = t.units_id"
                + " JOIN eol_traits.term n ON n.id = t.normal_units_id WHERE t.trait_pk = 'r999-pk900000013'"))
                .containsExactly("M 12.5 mm " + NamedValues.value(MILLIMETRE) + " 1.25 " + NamedValues.value(CENTIMETRE));
    }

    @Test
    void pageValue_roundTrips() throws SQLException {
        EolTrait written = new EolTrait(EolTraitName.fromTraitPk("R999-PK900000014"),
                TestEolTraitIdentifiers.Pages.ApisMellifera, TestEolTraitIdentifiers.Resources.PaleobiologyDatabase.name,
                TestEolTraitIdentifiers.Terms.VisitFlowersOf.uri, EolTraitValue.PageValue.of(EolPageId.of("1151806")),
                null, null, null, null, null, null, null, null, null, Set.of(), Set.of(), Set.of(), List.of());

        repository().insert(written);

        assertThat(repository().getByName(written.name())).hasValueSatisfying(read ->
                assertThat(read).usingRecursiveComparison().isEqualTo(written));
        assertThat(strings("SELECT value_kind || ' ' || object_page_id || ' ' || (value_term_id IS NULL)"
                + " || ' ' || (literal_id IS NULL) FROM eol_traits.trait WHERE trait_pk = 'r999-pk900000014'"))
                .containsExactly("P 1151806 true true");
    }

    @Test
    void personLinks_roundTripAsSets() throws SQLException {
        EolTermUri other = EolTraitEntityRepositoryRdbmsIT.CONTRIBUTOR;
        EolTraitEntityRepositoryRdbmsIT.writeTermsOf(rdbms.mapper(EolTermMapper.class), EolTraitEntityRepositoryRdbmsIT.person(other));
        EolTrait written = new EolTrait(EolTraitName.fromTraitPk("R999-PK900000015"),
                TestEolTraitIdentifiers.Pages.ApisMellifera, TestEolTraitIdentifiers.Resources.PaleobiologyDatabase.name,
                TestEolTraitIdentifiers.Terms.FirstAppearance.uri, measurement(), null, null, null, null, null, null,
                null, null, null, Set.of(SAMPLE_PERSON, other), Set.of(other), Set.of(SAMPLE_PERSON), List.of());

        repository().insert(written);

        EolTrait read = repository().getByName(written.name()).orElseThrow();
        assertThat(read.compilers()).containsExactlyInAnyOrder(SAMPLE_PERSON, other);
        assertThat(read.contributors()).containsExactly(other);
        assertThat(read.determinedBy()).containsExactly(SAMPLE_PERSON);
        assertThat(strings("SELECT p.role FROM eol_traits.trait_person p JOIN eol_traits.trait t ON t.id = p.trait_id"
                + " WHERE t.trait_pk = 'r999-pk900000015' ORDER BY p.role")).containsExactly("C", "C", "D", "N");
    }

    @Test
    void metadataOrder_isKept() {
        EolMetadataName first = TestEolTraitIdentifiers.Metadata.ApisDistributionReference.name;
        EolMetadataName second = TestEolTraitIdentifiers.Metadata.ApisDistributionSecondReference.name;
        EolTrait forwards = trait("R999-PK900000016", measurement(), List.of(first, second));
        EolTrait backwards = trait("R999-PK900000017", measurement(), List.of(second, first));

        repository().insert(forwards);
        repository().insert(backwards);

        Map<EolTraitName, EolTrait> read = repository().getByEntityNameSet(Set.of(forwards.name(), backwards.name()))
                .stream().collect(Collectors.toMap(EolTrait::name, Function.identity()));
        assertThat(read.get(forwards.name()).metadata()).containsExactly(first, second);
        assertThat(read.get(backwards.name()).metadata()).containsExactly(second, first);
    }

    /**
     * A row whose kind says term but holds no value term: the row is observed at WARN, and the record is handed on
     * with an invalid value for the consumer to refuse (J4).
     */
    @Test
    void inconsistentValueKind_isRefusedOnRead() throws SQLException {
        execute("INSERT INTO eol_traits.trait (trait_pk, page_id, resource_id, predicate_id, value_kind)"
                + " SELECT 'r999-pk900000018', 1045608, 452, id, 'T' FROM eol_traits.term WHERE uri = '"
                + NamedValues.value(TestEolTraitIdentifiers.Terms.Habitat.uri) + "'");

        EolTrait read = repository().getByName(EolTraitName.of("r999-pk900000018")).orElseThrow();

        assertThat(read.value()).isInstanceOf(EolTraitValue.TermValue.class);
        assertThat(Observer.forClass(EolTraitStorageIT.class).forMethod("inconsistentValueKind_isRefusedOnRead")
                .namedEntity(read, "read").violations()).isNotEmpty();
        assertThat(counts.violationsUnder("EolTraitDbo.toEntity.row")).isNotEmpty();
    }

    /** The mock's twin is in {@code EolTraitRepositoryMockTest}. */
    @Test
    void partners_pastTheMost_keepsTheFirstOfEachSideAndPredicate() throws SQLException {
        String insert = "INSERT INTO eol_traits.trait (trait_pk, page_id, resource_id, predicate_id, value_kind, object_page_id)";
        String from = " FROM generate_series(1, 2501) n, eol_traits.term t WHERE t.uri = '"
                + NamedValues.value(TestEolTraitIdentifiers.Terms.HaveHost.uri) + "'";
        execute(insert + " SELECT 'r20-pk' || (900000000 + n), 1045608, 396, t.id, 'P', 900000000 + n" + from);
        execute(insert + " SELECT 'r21-pk' || (900000000 + n), 900000000 + n, 396, t.id, 'P', 1045608" + from);

        EolTraitRepositoryTest.assertTheMostOfEachSide(repository().partners(new EolPartnerSearch(
                TestEolTraitIdentifiers.Pages.ApisMellifera,
                Set.of(TestEolTraitIdentifiers.Terms.HaveHost.uri, TestEolTraitIdentifiers.Terms.VisitFlowersOf.uri),
                Set.of())));
    }

    private static EolTraitValue.Measurement measurement() {
        return EolTraitValue.Measurement.of("12.5 mm", MILLIMETRE, new BigDecimal("1.25"), CENTIMETRE);
    }

    private static EolTrait trait(String traitPk, EolTraitValue value, List<EolMetadataName> metadata) {
        return new EolTrait(EolTraitName.fromTraitPk(traitPk), TestEolTraitIdentifiers.Pages.ApisMellifera,
                TestEolTraitIdentifiers.Resources.PaleobiologyDatabase.name,
                TestEolTraitIdentifiers.Terms.FirstAppearance.uri, value, "Apis mellifera", "https://example.org/source",
                "Test citation, not EOL data", "Test method", "Test remarks, \"quoted\", with commas\nand a newline",
                "3", null, null, null, Set.of(), Set.of(), Set.of(), metadata);
    }

    private static void execute(String sql) throws SQLException {
        try (Statement statement = rdbms.connection().createStatement()) {
            statement.execute(sql);
        }
    }

    private static List<String> strings(String sql) throws SQLException {
        List<String> values = new ArrayList<>();
        try (Statement statement = rdbms.connection().createStatement(); ResultSet rows = statement.executeQuery(sql)) {
            while (rows.next()) values.add(rows.getString(1));
        }
        return values;
    }

    private static List<Long> longs(String sql) throws SQLException {
        List<Long> values = new ArrayList<>();
        try (Statement statement = rdbms.connection().createStatement(); ResultSet rows = statement.executeQuery(sql)) {
            while (rows.next()) values.add(rows.getLong(1));
        }
        return values;
    }
}
