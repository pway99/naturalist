package com.naturalist.seeder;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The three 2026-12-16 one-off scripts that bring a database to the photo store ({@code 2026-12-16-photos.sql},
 * {@code 2026-12-16-journal-zone-photo-ids.sql}, {@code 2026-12-16-organism-image-photo-ids.sql}), run in a scratch
 * schema built from the schemas as they stood before the photo store ({@code photo-store/before.sql}): with every table
 * empty, with rows in some, and each refusal. Everything runs in the extension's rolled-back transaction, so the schema,
 * the rows and the scripts' changes never outlive the test. What the photo migration does afterwards is
 * {@link PhotoMigrationIT}'s.
 */
class PhotoIdsMigrationIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private PhotoStoreSchemas schemas;

    @BeforeEach
    void databaseBeforeThePhotoStore() throws SQLException {
        schemas = new PhotoStoreSchemas(rdbms.connection());
        schemas.createBefore();
    }

    @Test
    void emptyTables_reachTheSchemaFilesAtOnce() throws SQLException {
        schemas.runTheScripts();
        schemas.createAfter();

        assertThat(schemas.columns(PhotoStoreSchemas.BEFORE)).isNotEmpty()
                .isEqualTo(schemas.columns(PhotoStoreSchemas.AFTER));
        assertThat(schemas.indexes(PhotoStoreSchemas.BEFORE)).isNotEmpty()
                .isEqualTo(schemas.indexes(PhotoStoreSchemas.AFTER));
        assertThat(schemas.constraints(PhotoStoreSchemas.BEFORE)).isNotEmpty()
                .isEqualTo(schemas.constraints(PhotoStoreSchemas.AFTER));
        assertThat(schemas.strings("SELECT count(*) FROM photo")).containsExactly("0");
    }

    @Test
    void tablesWithRows_keepResourceName_andGainANullablePhotoId_whileEmptyOnesReachTheSchemaFiles() throws SQLException {
        insertAZonePhotoAndAnInsectImage();

        schemas.runTheScripts();

        assertThat(schemas.columnsOf("zone_photo"))
                .contains("photo_id uuid YES", "resource_name character varying NO");
        assertThat(schemas.columnsOf("insect_image"))
                .contains("photo_id uuid YES", "resource_name character varying NO");
        for (String emptied : List.of("sighting_photo", "plant_image", "arachnid_image")) {
            assertThat(schemas.columnsOf(emptied)).as(emptied)
                    .contains("photo_id uuid NO")
                    .noneMatch(column -> column.startsWith("resource_name "));
        }
        assertThat(schemas.strings("SELECT resource_name || ' ' || coalesce(photo_id::text, 'null') FROM zone_photo"))
                .containsExactly("garden.jpg null");
        assertThat(schemas.strings("SELECT resource_name || ' ' || coalesce(photo_id::text, 'null') FROM insect_image"))
                .containsExactly("pipevine.jpg null");
    }

    @Test
    void photos_refusesWhenThePhotoTableExists() throws SQLException {
        schemas.run(PhotoStoreSchemas.PHOTOS_SCRIPT);
        List<String> snapshot = schemas.snapshot();

        assertThatThrownBy(() -> schemas.runRecoveringFromRefusal(PhotoStoreSchemas.PHOTOS_SCRIPT))
                .hasMessageContaining("Refusing to add the photos table: photo already exists");
        assertThat(schemas.snapshot()).isEqualTo(snapshot);
    }

    @Test
    void journalAndZone_refuseAMissingTable() throws SQLException {
        schemas.execute("DROP TABLE zone_photo CASCADE");
        List<String> snapshot = schemas.snapshot(List.of("sighting_photo"));

        assertThatThrownBy(() -> schemas.runRecoveringFromRefusal(PhotoStoreSchemas.JOURNAL_ZONE_SCRIPT))
                .hasMessageContaining("Refusing to change zone_photo: the table does not exist");
        assertThat(schemas.snapshot(List.of("sighting_photo"))).isEqualTo(snapshot);
    }

    @Test
    void journalAndZone_refuseATableWithoutResourceName() throws SQLException {
        schemas.execute("ALTER TABLE sighting_photo DROP COLUMN resource_name");
        List<String> snapshot = schemas.snapshot();

        assertThatThrownBy(() -> schemas.runRecoveringFromRefusal(PhotoStoreSchemas.JOURNAL_ZONE_SCRIPT))
                .hasMessageContaining("Refusing to change sighting_photo: it has no resource_name column");
        assertThat(schemas.snapshot()).isEqualTo(snapshot);
    }

    @Test
    void journalAndZone_refuseWhenRunTwice() throws SQLException {
        insertAZonePhotoAndAnInsectImage();
        schemas.run(PhotoStoreSchemas.JOURNAL_ZONE_SCRIPT);
        List<String> snapshot = schemas.snapshot();

        assertThatThrownBy(() -> schemas.runRecoveringFromRefusal(PhotoStoreSchemas.JOURNAL_ZONE_SCRIPT))
                .hasMessageContaining("Refusing to change sighting_photo: it has no resource_name column");
        assertThat(schemas.snapshot()).isEqualTo(snapshot);
    }

    @Test
    void journalAndZone_refuseATableThatAlreadyHasPhotoId() throws SQLException {
        schemas.execute("ALTER TABLE zone_photo ADD COLUMN photo_id UUID");
        List<String> snapshot = schemas.snapshot();

        assertThatThrownBy(() -> schemas.runRecoveringFromRefusal(PhotoStoreSchemas.JOURNAL_ZONE_SCRIPT))
                .hasMessageContaining("Refusing to change zone_photo: it already has a photo_id column");
        assertThat(schemas.snapshot()).isEqualTo(snapshot);
    }

    @Test
    void organismImages_refuseAMissingTable() throws SQLException {
        schemas.execute("DROP TABLE plant_image CASCADE");
        List<String> snapshot = schemas.snapshot(List.of("insect_image", "arachnid_image"));

        assertThatThrownBy(() -> schemas.runRecoveringFromRefusal(PhotoStoreSchemas.ORGANISM_SCRIPT))
                .hasMessageContaining("Refusing to change plant_image: the table does not exist");
        assertThat(schemas.snapshot(List.of("insect_image", "arachnid_image"))).isEqualTo(snapshot);
    }

    @Test
    void organismImages_refuseATableWithoutResourceName() throws SQLException {
        schemas.execute("ALTER TABLE arachnid_image DROP COLUMN resource_name");
        List<String> snapshot = schemas.snapshot();

        assertThatThrownBy(() -> schemas.runRecoveringFromRefusal(PhotoStoreSchemas.ORGANISM_SCRIPT))
                .hasMessageContaining("Refusing to change arachnid_image: it has no resource_name column");
        assertThat(schemas.snapshot()).isEqualTo(snapshot);
    }

    @Test
    void organismImages_refuseWhenRunTwice() throws SQLException {
        insertAZonePhotoAndAnInsectImage();
        schemas.run(PhotoStoreSchemas.ORGANISM_SCRIPT);
        List<String> snapshot = schemas.snapshot();

        // insect_image kept resource_name (it has a row), so the first refusal is its photo_id
        assertThatThrownBy(() -> schemas.runRecoveringFromRefusal(PhotoStoreSchemas.ORGANISM_SCRIPT))
                .hasMessageContaining("Refusing to change insect_image: it already has a photo_id column");
        assertThat(schemas.snapshot()).isEqualTo(snapshot);
    }

    @Test
    void organismImages_refuseATableThatAlreadyHasPhotoId() throws SQLException {
        schemas.execute("ALTER TABLE plant_image ADD COLUMN photo_id UUID");
        List<String> snapshot = schemas.snapshot();

        assertThatThrownBy(() -> schemas.runRecoveringFromRefusal(PhotoStoreSchemas.ORGANISM_SCRIPT))
                .hasMessageContaining("Refusing to change plant_image: it already has a photo_id column");
        assertThat(schemas.snapshot()).isEqualTo(snapshot);
    }

    @Test
    void eachScriptIsOneStatement_andDropsNoTable() {
        for (Path script : List.of(PhotoStoreSchemas.PHOTOS_SCRIPT, PhotoStoreSchemas.JOURNAL_ZONE_SCRIPT,
                PhotoStoreSchemas.ORGANISM_SCRIPT)) {
            String sql = PhotoStoreSchemas.read(script);
            String tag = sql.contains("$photos$") ? "\\$photos\\$" : "\\$photo_ids\\$";

            assertThat(Arrays.stream(sql.split(tag)).map(String::strip).toList()).as(script.toString()).hasSize(3);
            assertThat(sql.toUpperCase(Locale.ROOT)).as(script.toString()).doesNotContain("DROP TABLE");
        }
    }

    private void insertAZonePhotoAndAnInsectImage() throws SQLException {
        schemas.execute("INSERT INTO zone_info (zone_id, name, type, owner_name, sharing) VALUES"
                + " ('019b1beb-d900-7886-8348-4914a9e51501', 'Backyard', 'GARDEN', 'patrick-way', 'EVERYONE')");
        schemas.execute("INSERT INTO zone_photo (id, zone_id, taken_on, date_added, resource_name)"
                + " SELECT '019b2b00-0000-7000-8000-000000000001', id, DATE '2026-05-01', now(), 'garden.jpg'"
                + " FROM zone_info");
        schemas.execute("INSERT INTO insect_image (id, parent_rank, parent_name, date_added, resource_name)"
                + " VALUES ('019b2b00-0000-7000-8000-000000000002', 'SPECIES', 'battus-philenor', now(), 'pipevine.jpg')");
    }
}
