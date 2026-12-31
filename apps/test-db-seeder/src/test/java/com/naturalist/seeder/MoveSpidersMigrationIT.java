package com.naturalist.seeder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.sql.Savepoint;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The one-off script that moves the spiders out of insects into arachnids in the hosted database
 * ({@code deploy/migrations/2026-12-06-move-spiders-to-arachnids.sql}), run against a scratch schema that holds the
 * hosted database's pre-move shape: main's insects schema, the library schema, the pre-move catalog fan-in view, and
 * the rows in {@code move-spiders/hosted-rows-before-the-move.sql}. The search path is the scratch schema alone, so
 * nothing the script names can reach the standing database's {@code public} schema, and each test runs in the
 * extension's rolled-back transaction, so the scratch schema never outlives it.
 */
class MoveSpidersMigrationIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private static final String SCRATCH = "move_spiders_scratch";

    private static final String EXPECTED = "move_spiders_expected";

    private static final Path SCRIPT = Path.of("../../deploy/migrations/2026-12-06-move-spiders-to-arachnids.sql");

    private static final String PLACEHOLDER = "Identified via vision — description pending.";

    private static final List<String> LEVELS = List.of("preschool", "elementary", "secondary", "university");

    private static final List<String> SPIDER_NAMES = List.of("araneae", "thomisidae", "misumessus", "misumessus-oblongus");

    /** The seed's families that main's insect JSON never held, which the script adds from the arachnids seed. */
    private static final List<String> SEED_ONLY_FAMILIES = List.of("lycosidae", "araneidae", "salticidae");

    /** The seed's other real orders, genera and species, which the script adds from the arachnids seed. */
    private static final List<String> SEED_ONLY_ORDERS = List.of("opiliones", "pseudoscorpiones", "mesostigmata");

    private static final List<String> SEED_ONLY_GENERA = List.of("argiope", "pardosa", "phidippus");

    private static final List<String> SEED_ONLY_SPECIES = List.of("argiope-aurantia", "pardosa-milvina", "phidippus-audax");

    private Connection connection;

    @BeforeEach
    void buildTheHostedShape() throws SQLException {
        connection = rdbms.connection();
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + SCRATCH);
            statement.execute("SET LOCAL search_path TO " + SCRATCH);
            statement.execute(resource("move-spiders/insects-before-the-move.sql"));
            statement.execute(resource("schema/library.sql"));
            statement.execute(resource("move-spiders/hosted-rows-before-the-move.sql"));
        }
    }

    @Test
    void movesTheWholeSubtree() throws SQLException {
        Run run = runTheScript();

        assertThat(run.failureMessage()).isNull();
        for (String table : List.of("insect_order", "insect_family", "insect_genus", "insect_species")) {
            assertThat(strings("SELECT name FROM " + table)).doesNotContainAnyElementsOf(SPIDER_NAMES);
        }
        assertThat(strings("SELECT subject FROM insect_observation")).containsExactly("danaus-plexippus");
        assertThat(strings("SELECT parent_name FROM insect_image")).containsExactly("danaus-plexippus");
        assertThat(count("SELECT count(*) FROM insect_observation_candidate")).isZero();
        assertThat(count("SELECT count(*) FROM insect_species_habitat_zone")).isZero();
        assertThat(count("SELECT count(*) FROM insect_species_common_name")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM insect_family_common_name")).isZero();

        assertThat(strings("SELECT name || ' ' || taxonomic_order || ' ' || placed_in FROM arachnid_order"))
                .containsExactlyInAnyOrder("araneae Araneae arachnida", "opiliones Opiliones arachnida",
                        "pseudoscorpiones Pseudoscorpiones arachnida", "mesostigmata Mesostigmata arachnida");
        assertThat(strings("SELECT f.name || ' ' || f.taxonomic_family || ' ' || f.hunting_strategy || ' ' || o.name"
                + " FROM arachnid_family f JOIN arachnid_order o ON f.order_id = o.id"))
                .containsExactlyInAnyOrder("thomisidae Thomisidae AMBUSH araneae",
                        "lycosidae Lycosidae ACTIVE_PURSUIT araneae", "araneidae Araneidae WEB_BUILDER araneae",
                        "salticidae Salticidae AMBUSH araneae");
        assertThat(strings("SELECT label FROM arachnid_family_common_name"))
                .containsExactlyInAnyOrder("crab spiders", "wolf spiders", "orb weavers", "jumping spiders");
        assertThat(strings("SELECT label FROM arachnid_order_common_name"))
                .containsExactlyInAnyOrder("spiders", "harvestmen", "daddy longlegs", "pseudoscorpions", "predatory mites");
        assertThat(strings("SELECT g.name || ' ' || g.taxonomic_family || ' ' || g.taxonomic_genus || ' ' || f.name"
                + " FROM arachnid_genus g JOIN arachnid_family f ON g.family_id = f.id"))
                .containsExactlyInAnyOrder("misumessus Thomisidae Misumessus thomisidae",
                        "argiope Araneidae Argiope araneidae", "pardosa Lycosidae Pardosa lycosidae",
                        "phidippus Salticidae Phidippus salticidae");
        assertThat(strings("SELECT s.name || ' ' || s.epithet || ' ' || coalesce(s.hunting_strategy, '-') || ' '"
                + " || s.sighting_notes || ' ' || s.description_university || ' ' || g.name"
                + " FROM arachnid_species s JOIN arachnid_genus g ON s.genus_id = g.id WHERE s.name = 'misumessus-oblongus'"))
                .containsExactly("misumessus-oblongus oblongus - On the underside of a mallow calyx."
                        + " Misumessus oblongus (Keyserling, 1880). misumessus");
        assertThat(strings("SELECT name FROM arachnid_species")).containsExactlyInAnyOrder("misumessus-oblongus",
                "argiope-aurantia", "pardosa-milvina", "phidippus-audax");
        assertThat(strings("SELECT label FROM arachnid_species_common_name s JOIN arachnid_species sp ON s.species_id = sp.id"
                + " WHERE sp.name = 'misumessus-oblongus'")).containsExactly("Green Crab Spider");
        assertThat(strings("SELECT id || ' ' || subject_rank || ' ' || subject || ' ' || observed_by || ' '"
                + " || identification_confidence FROM arachnid_observation"))
                .containsExactly("019f5f92-64d7-797a-832f-bf56b8556939 SPECIES misumessus-oblongus patrick-way 0.78");
        assertThat(strings("SELECT ordinal || ' ' || scientific_name FROM arachnid_observation_candidate"))
                .containsExactlyInAnyOrder("0 Misumena vatia", "1 Mecaphesa species");
        assertThat(strings("SELECT parent_rank || ' ' || parent_name || ' ' || resource_name || ' '"
                + " || coalesce(observation_id::text, '-') FROM arachnid_image"))
                .containsExactlyInAnyOrder(
                        "SPECIES misumessus-oblongus 019f5f92-05e3-72ec-bc50-e6acdb7b9af4.jpg 019f5f92-64d7-797a-832f-bf56b8556939",
                        "FAMILY thomisidae 019f6000-0000-7000-8000-0000000000aa.jpg -");

        assertThat(run.notices()).contains("move-photo 019f5f92-05e3-72ec-bc50-e6acdb7b9af4.jpg",
                "move-photo 019f6000-0000-7000-8000-0000000000aa.jpg");
        assertThat(run.notices()).noneMatch(notice -> notice.contains("0000000000bb"));
        assertThat(run.notices()).contains("added from the arachnids seed: 3 orders, 3 families, 3 genera, 3 species");
        assertThat(run.notices()).contains("dropped, insects-only and not carried over: 0 supporting plants,"
                + " 1 habitat zones, 0 habitat layers, 0 protected stages");

        assertThat(strings("SELECT domain FROM catalog_search_token WHERE slug = 'misumessus-oblongus' AND is_slug"))
                .containsExactly("arachnids");
        assertThat(strings("SELECT domain FROM catalog_search_token WHERE slug = 'danaus-plexippus' AND is_slug"))
                .containsExactly("insects");
    }

    /**
     * The vision placeholder gives way to the arachnids seed's authored text, which this reads from the seed JSON
     * itself, so the script's literals cannot drift from it unnoticed.
     */
    @Test
    void replacesThePlaceholderWithTheAuthoredText() throws SQLException {
        assertThat(runTheScript().failureMessage()).isNull();

        JsonNode family = seed("arachnid-families.json", "thomisidae");
        assertDescription("arachnid_order", "araneae", seed("arachnid-orders.json", "araneae").get("description"));
        assertDescription("arachnid_family", "thomisidae", family.get("description"));
        assertDescription("arachnid_genus", "misumessus", seed("arachnid-genera.json", "misumessus").get("description"));
        assertThat(strings("SELECT sighting_notes FROM arachnid_family WHERE name = 'thomisidae'"))
                .containsExactly(family.get("sightingNotes").asText());
        assertThat(familyCommonNames("thomisidae")).containsExactly(commonNames(family));
        assertThat(commonNamesOf("order", "araneae"))
                .containsExactly(commonNames(seed("arachnid-orders.json", "araneae")));
        assertThat(strings("SELECT description_university FROM arachnid_species WHERE name = 'misumessus-oblongus'"))
                .containsExactly("Misumessus oblongus (Keyserling, 1880).");
    }

    /**
     * The seed's families main's insect JSON never held are added from the arachnids seed, whole: the script's
     * literals must equal the seed JSON, as for the placeholder text.
     */
    @Test
    void addsTheSeedFamiliesTheSubtreeLacks() throws SQLException {
        assertThat(runTheScript().failureMessage()).isNull();

        for (String name : SEED_ONLY_FAMILIES) {
            JsonNode family = seed("arachnid-families.json", name);
            assertDescription("arachnid_family", name, family.get("description"));
            assertThat(strings("SELECT f.taxonomic_family || ' ' || f.hunting_strategy || ' ' || coalesce(f.sighting_notes, '-') || ' ' || o.name"
                    + " FROM arachnid_family f JOIN arachnid_order o ON f.order_id = o.id WHERE f.name = '" + name + "'"))
                    .as(name)
                    .containsExactly(family.get("family").asText() + " " + family.get("huntingStrategy").asText() + " "
                            + orDash(family.get("sightingNotes")) + " " + family.get("orderName").asText());
            assertThat(familyCommonNames(name)).as(name).containsExactly(commonNames(family));
        }
    }

    /** The seed's other real orders, genera and species are added whole too: the literals must equal the seed JSON. */
    @Test
    void addsTheSeedTaxaBeyondTheSpiders() throws SQLException {
        assertThat(runTheScript().failureMessage()).isNull();

        for (String name : SEED_ONLY_ORDERS) {
            JsonNode order = seed("arachnid-orders.json", name);
            assertDescription("arachnid_order", name, order.get("description"));
            assertThat(strings("SELECT taxonomic_order || ' ' || placed_in FROM arachnid_order WHERE name = '" + name + "'"))
                    .as(name)
                    .containsExactly(order.get("order").asText() + " " + order.get("placedIn").asText());
            assertThat(commonNamesOf("order", name)).as(name).containsExactly(commonNames(order));
        }
        for (String name : SEED_ONLY_GENERA) {
            JsonNode genus = seed("arachnid-genera.json", name);
            assertDescription("arachnid_genus", name, genus.get("description"));
            assertThat(strings("SELECT g.taxonomic_family || ' ' || g.taxonomic_genus || ' ' || f.name"
                    + " FROM arachnid_genus g JOIN arachnid_family f ON g.family_id = f.id WHERE g.name = '" + name + "'"))
                    .as(name)
                    .containsExactly(genus.get("family").asText() + " " + genus.get("genus").asText() + " "
                            + genus.get("familyName").asText());
            assertThat(commonNamesOf("genus", name)).as(name).containsExactly(commonNames(genus));
        }
        for (String name : SEED_ONLY_SPECIES) {
            JsonNode species = seed("arachnid-species.json", name);
            assertDescription("arachnid_species", name, species.get("description"));
            assertThat(strings("SELECT s.epithet || ' ' || coalesce(s.hunting_strategy, '-') || ' '"
                    + " || coalesce(s.sighting_notes, '-') || ' ' || g.name"
                    + " FROM arachnid_species s JOIN arachnid_genus g ON s.genus_id = g.id WHERE s.name = '" + name + "'"))
                    .as(name)
                    .containsExactly(species.get("epithet").asText() + " " + orDash(species.get("huntingStrategy")) + " "
                            + orDash(species.get("sightingNotes")) + " " + species.get("genusName").asText());
            assertThat(commonNamesOf("species", name)).as(name).containsExactly(commonNames(species));
        }
    }

    /** A seed family the subtree already holds moves as it is, and an order that has a common name keeps it alone. */
    @Test
    void leavesASeedFamilyTheSubtreeHoldsAndAnExistingOrderCommonName() throws SQLException {
        execute("INSERT INTO insect_family (name, order_id, taxonomic_family, description_preschool, description_elementary,"
                + " description_secondary, description_university)"
                + " SELECT 'lycosidae', id, 'Lycosidae', 'w', 'w', 'w', 'w' FROM insect_order WHERE name = 'araneae'");
        execute("INSERT INTO insect_order_common_name (order_id, label, locale)"
                + " SELECT id, 'true spiders', 'en' FROM insect_order WHERE name = 'araneae'");

        assertThat(runTheScript().failureMessage()).isNull();

        assertThat(strings("SELECT description_preschool || ' ' || hunting_strategy || ' ' || coalesce(sighting_notes, '-')"
                + " FROM arachnid_family WHERE name = 'lycosidae'"))
                .containsExactly("w ACTIVE_PURSUIT -");
        assertThat(familyCommonNames("lycosidae")).isEmpty();
        assertDescription("arachnid_family", "araneidae", seed("arachnid-families.json", "araneidae").get("description"));
        assertThat(commonNamesOf("order", "araneae")).containsExactly("true spiders en");
    }

    @Test
    void leavesAnEditedDescriptionAndAnExistingCommonName() throws SQLException {
        execute("UPDATE insect_genus SET description_preschool = 'Edited on the site.' WHERE name = 'misumessus'");
        execute("INSERT INTO insect_family_common_name (family_id, label, locale)"
                + " SELECT id, 'flower crab spiders', 'en' FROM insect_family WHERE name = 'thomisidae'");

        assertThat(runTheScript().failureMessage()).isNull();

        assertThat(strings("SELECT description_preschool || ' / ' || description_elementary || ' / '"
                + " || description_secondary || ' / ' || description_university FROM arachnid_genus WHERE name = 'misumessus'"))
                .containsExactly("Edited on the site. / " + PLACEHOLDER + " / " + PLACEHOLDER + " / " + PLACEHOLDER);
        assertThat(familyCommonNames("thomisidae")).containsExactly("flower crab spiders en");
        assertDescription("arachnid_family", "thomisidae", seed("arachnid-families.json", "thomisidae").get("description"));
    }

    /**
     * What db-init's drift check needed on 2026-12-06: the tables and views the script creates are the ones arachnids.sql
     * declared then. The expected schema is the frozen {@code move-spiders/arachnids-after-the-move.sql}, which pins the
     * 2026-12-06 schema, not today's {@code schema/arachnids.sql}: a column added or changed later (arachnid_image's
     * photo_id, 2026-12-16) is checked by its own migration's test, not by this one.
     */
    @Test
    void createsWhatTheArachnidsSchemaDeclares() throws SQLException {
        assertThat(runTheScript().failureMessage()).isNull();
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA " + EXPECTED);
            statement.execute("SET LOCAL search_path TO " + EXPECTED);
            statement.execute(resource("move-spiders/arachnids-after-the-move.sql"));
            statement.execute("SET LOCAL search_path TO " + SCRATCH);
        }
        assertThat(arachnidColumns(SCRATCH)).isNotEmpty().isEqualTo(arachnidColumns(EXPECTED));
        assertThat(arachnidIndexes(SCRATCH)).isNotEmpty().isEqualTo(arachnidIndexes(EXPECTED));
    }

    @Test
    void refusesWhenAFeatureIsAssignedToASpider() throws SQLException {
        execute("INSERT INTO insect_feature_assignment (id, feature_id, rank, rank_name, ordinal)"
                + " VALUES ('019f6000-0000-7000-8000-000000000fa2', '019f6000-0000-7000-8000-000000000f01', 'FAMILY', 'thomisidae', 0)");

        assertRefusedUnchanged("insect_feature_assignment", "thomisidae");
    }

    @Test
    void refusesAFamilyWithNoKnownHuntingStrategy() throws SQLException {
        execute("INSERT INTO insect_family (name, order_id, taxonomic_family, description_preschool, description_elementary,"
                + " description_secondary, description_university)"
                + " SELECT 'philodromidae', id, 'Philodromidae', 'p', 'p', 'p', 'p' FROM insect_order WHERE name = 'araneae'");

        assertRefusedUnchanged("philodromidae");
    }

    @Test
    void refusesACitationOnASpider() throws SQLException {
        execute("INSERT INTO citation_association (id, citation_id, subject_domain, subject_rank, subject_name)"
                + " SELECT '019f6000-0000-7000-8000-000000000c02', id, 'insects', 'GENUS', 'misumessus' FROM citation");

        assertRefusedUnchanged("citation_association", "misumessus");
    }

    @Test
    void refusesALifeStageOfASpider() throws SQLException {
        execute("INSERT INTO insect_life_stage (name, stage_kind, parent_rank, parent_name, description_preschool,"
                + " description_elementary, description_secondary, description_university)"
                + " VALUES ('misumessus-oblongus-adult', 'ADULT', 'SPECIES', 'misumessus-oblongus', 'a', 'a', 'a', 'a')");

        assertRefusedUnchanged("insect_life_stage", "misumessus-oblongus");
    }

    @Test
    void refusesAFunctionalRoleOfASpider() throws SQLException {
        execute("INSERT INTO insect_functional_role (id, parent_rank, parent_name, beneficial)"
                + " VALUES ('019f6000-0000-7000-8000-000000000e02', 'SPECIES', 'misumessus-oblongus', true)");

        assertRefusedUnchanged("insect_functional_role", "misumessus-oblongus");
    }

    @Test
    void refusesASpiderAsAnotherLifeStagesParasitoidHost() throws SQLException {
        execute("INSERT INTO insect_life_stage_parasitoid_host (life_stage_id, ordinal, species_name)"
                + " SELECT id, 0, 'misumessus-oblongus' FROM insect_life_stage WHERE name = 'danaus-plexippus-larva'");

        assertRefusedUnchanged("insect_life_stage_parasitoid_host", "misumessus-oblongus");
    }

    @Test
    void refusesAnImageWhoseParentStaysButWhoseObservationMoves() throws SQLException {
        execute("INSERT INTO insect_image (id, parent_rank, parent_name, date_added, resource_name, observation_id)"
                + " VALUES ('019f6000-0000-7000-8000-000000000b03', 'SPECIES', 'danaus-plexippus', '2026-08-03T10:00:00Z',"
                + " '019f6000-0000-7000-8000-0000000000cc.jpg', '019f5f92-64d7-797a-832f-bf56b8556939')");

        assertRefusedUnchanged("insect_image", "019f6000-0000-7000-8000-0000000000cc.jpg");
    }

    @Test
    void refusesWhenTheArachnidTablesAlreadyExist() throws SQLException {
        execute("CREATE TABLE arachnid_order (id BIGINT)");

        assertRefusedUnchanged("arachnid_order already exists");
    }

    private void assertRefusedUnchanged(String... named) throws SQLException {
        Map<String, String> before = snapshot();

        Run run = runTheScript();

        assertThat(run.failureMessage()).isNotNull().contains(named);
        assertThat(snapshot()).isEqualTo(before);
    }

    private record Run(SQLException failure, List<String> notices) {

        String failureMessage() {
            return failure == null ? null : failure.getMessage();
        }
    }

    /** Runs the script as psql would, one statement, inside a savepoint so a refusal leaves the test's transaction usable. */
    private Run runTheScript() throws SQLException {
        String script;
        try {
            script = Files.readString(SCRIPT, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Savepoint savepoint = connection.setSavepoint();
        List<String> notices = new ArrayList<>();
        try (Statement statement = connection.createStatement()) {
            try {
                statement.execute(script);
            } catch (SQLException failure) {
                connection.rollback(savepoint);
                return new Run(failure, notices);
            }
            for (SQLWarning warning = statement.getWarnings(); warning != null; warning = warning.getNextWarning()) {
                notices.add(warning.getMessage());
            }
        }
        connection.releaseSavepoint(savepoint);
        return new Run(null, notices);
    }

    /** Every table and view in the scratch schema, with a digest of its rows. */
    private Map<String, String> snapshot() throws SQLException {
        Map<String, String> digests = new TreeMap<>();
        for (String table : strings("SELECT table_name FROM information_schema.tables WHERE table_schema = '" + SCRATCH + "'")) {
            digests.put(table, strings("SELECT coalesce(md5(string_agg(t::text, '|' ORDER BY t::text)), 'empty') FROM " + table + " t").getFirst());
        }
        return digests;
    }

    private List<String> arachnidColumns(String schema) throws SQLException {
        return strings("SELECT table_name || '.' || column_name || ' ' || data_type || ' ' || is_nullable"
                + " || ' ' || coalesce(character_maximum_length::text, '-') FROM information_schema.columns"
                + " WHERE table_schema = '" + schema + "' AND table_name LIKE 'arachnid%' ORDER BY 1");
    }

    private List<String> arachnidIndexes(String schema) throws SQLException {
        return strings("SELECT replace(indexdef, '" + schema + ".', '') FROM pg_indexes WHERE schemaname = '" + schema
                + "' AND tablename LIKE 'arachnid%' ORDER BY 1");
    }

    private void assertDescription(String table, String name, JsonNode description) throws SQLException {
        for (String level : LEVELS) {
            assertThat(strings("SELECT description_" + level + " FROM " + table + " WHERE name = '" + name + "'"))
                    .as("%s %s %s", table, name, level)
                    .containsExactly(description.get(level).asText());
        }
    }

    private List<String> familyCommonNames(String family) throws SQLException {
        return commonNamesOf("family", family);
    }

    /** A rank's common names, each as {@code label locale}, sorted: {@code rank} is order, family, genus or species. */
    private List<String> commonNamesOf(String rank, String name) throws SQLException {
        return strings("SELECT cn.label || ' ' || cn.locale FROM arachnid_" + rank + "_common_name cn"
                + " JOIN arachnid_" + rank + " r ON cn." + rank + "_id = r.id WHERE r.name = '" + name + "' ORDER BY 1");
    }

    /** A seed JSON value as the SQL above reads it: {@code -} for a null. */
    private static String orDash(JsonNode value) {
        return value == null || value.isNull() ? "-" : value.asText();
    }

    /**
     * A seed entry's common names, each as {@code label locale}, in the order {@link #familyCommonNames} reads them.
     * The seed names are all English, the locale the script of that day wrote.
     */
    private static String[] commonNames(JsonNode entry) {
        List<String> names = new ArrayList<>();
        for (JsonNode commonName : entry.get("commonNames")) {
            names.add(commonName.asText() + " en");
        }
        return names.stream().sorted().toArray(String[]::new);
    }

    /** One entry of the arachnids seed JSON ({@code arachnids-repository-test}), by its name. */
    private static JsonNode seed(String file, String name) {
        try {
            for (JsonNode entry : new ObjectMapper().readTree(resource("arachnids/" + file))) {
                if (name.equals(entry.get("name").asText())) {
                    return entry;
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        throw new IllegalStateException("No " + name + " in " + file);
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private long count(String sql) throws SQLException {
        return Long.parseLong(strings(sql).getFirst());
    }

    private List<String> strings(String sql) throws SQLException {
        List<String> values = new ArrayList<>();
        try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery(sql)) {
            while (rows.next()) {
                values.add(rows.getString(1));
            }
        }
        return values;
    }

    private static String resource(String name) {
        try (InputStream in = MoveSpidersMigrationIT.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("Resource not found: " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
