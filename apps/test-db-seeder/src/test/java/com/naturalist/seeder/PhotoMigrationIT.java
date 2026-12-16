package com.naturalist.seeder;

import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The one-off {@link PhotoMigration}, run in a scratch schema built from the schemas as they stood before the photo store
 * ({@code photo-store/before.sql}), holding rows, after the three 2026-12-16 scripts, over a scratch image-store root
 * (a temporary directory) holding the files those rows name. Every old reference must resolve to a photo, no file may be
 * lost, the end state must be the schema files' ({@code photo-store/after.sql}), and a second run, or a rerun after an
 * interrupted one, must change nothing more. Everything runs in the extension's rolled-back transaction.
 */
class PhotoMigrationIT {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    private static final String BACKYARD_PHOTO = "019b2b00-0000-7000-8000-000000000101";

    private static final String POND_PHOTO = "019b2b00-0000-7000-8000-000000000102";

    private static final String SIGHTING_PHOTO = "019b2b00-0000-7000-8000-000000000103";

    @TempDir
    Path root;

    private Connection connection;

    private PhotoStoreSchemas schemas;

    @BeforeEach
    void databaseBeforeThePhotoStore() throws SQLException {
        connection = rdbms.connection();
        schemas = new PhotoStoreSchemas(connection);
        schemas.createBefore();
    }

    @Test
    void theDockerStack_keepsItsOneZonePhoto_publicSinceItsZoneIsSharedWithEveryone() throws Exception {
        insertZones();
        insertZonePhoto(BACKYARD_PHOTO, "Backyard", "backyard.jpg");
        file("zone", "backyard.jpg", "backyard bytes");
        file("zone/tiles", "backyard.jpg", "backyard tile");
        schemas.runTheScripts();

        PhotoMigration.Report report = PhotoMigration.migrate(connection, root);

        assertThat(schemas.strings("SELECT p.owner_name || ' ' || p.visibility || ' ' || p.file_name"
                + " FROM zone_photo z JOIN photo p ON p.id = z.photo_id"))
                .containsExactly("patrick-way PUBLIC backyard.jpg");
        assertThat(read("photos", "backyard.jpg")).isEqualTo("backyard bytes");
        assertThat(read("photos/tiles", "backyard.jpg")).isEqualTo("backyard tile");
        assertThat(read("zone", "backyard.jpg")).isEqualTo("backyard bytes");
        assertThat(report.photosWritten()).isEqualTo(1);
        assertThat(report.oldFiles()).containsExactly(root.resolve("zone/backyard.jpg"),
                root.resolve("zone/tiles/backyard.jpg"));
        assertTheSchemaFiles();
    }

    @Test
    void everyOldReference_resolvesToAPhoto_ownedAndVisibleAsRuled() throws Exception {
        everyKindOfPhoto();

        PhotoMigration.migrate(connection, root);

        assertThat(schemas.strings("SELECT z.id || ' ' || p.owner_name || ' ' || p.visibility || ' ' || p.file_name"
                + " FROM zone_photo z JOIN photo p ON p.id = z.photo_id ORDER BY 1"))
                .containsExactly(BACKYARD_PHOTO + " patrick-way PUBLIC backyard.jpg",
                        POND_PHOTO + " delia PRIVATE pond.jpg");
        assertThat(schemas.strings("SELECT s.id || ' ' || p.owner_name || ' ' || p.visibility || ' ' || p.file_name"
                + " || ' ' || (p.added_on = s.date_added) FROM sighting_photo s JOIN photo p ON p.id = s.photo_id"))
                .containsExactly(SIGHTING_PHOTO + " patrick-way PRIVATE swallowtail.jpg true");
        assertThat(schemas.strings("SELECT coalesce(p.owner_name, 'none') || ' ' || p.visibility || ' ' || p.file_name"
                + " FROM (SELECT photo_id FROM insect_image UNION ALL SELECT photo_id FROM plant_image"
                + " UNION ALL SELECT photo_id FROM arachnid_image) i JOIN photo p ON p.id = i.photo_id ORDER BY 1"))
                .containsExactly("none PUBLIC beetle.jpg", "none PUBLIC crab-spider.jpg", "none PUBLIC oak.jpg",
                        "none PUBLIC pipevine.jpg", "none PUBLIC pipevine.jpg");
        assertThat(schemas.strings("SELECT count(DISTINCT photo_id) FROM insect_image")).containsExactly("2");
        assertThat(schemas.strings("SELECT count(*) FROM photo")).containsExactly("7");
        assertThat(schemas.strings("SELECT count(*) FROM photo WHERE get_byte(uuid_send(id), 6) >> 4 = 7"))
                .containsExactly("7");
        assertTheSchemaFiles();
    }

    @Test
    void noFileIsLost_eachPhotoIsCopiedWithItsTile_andTheOldOnesAreLeftInPlace() throws Exception {
        everyKindOfPhoto();
        List<Path> before = allFiles();

        PhotoMigration.Report report = PhotoMigration.migrate(connection, root);

        assertThat(allFiles()).containsAll(before);
        for (String name : List.of("backyard.jpg", "pond.jpg", "swallowtail.jpg", "pipevine.jpg", "beetle.jpg",
                "oak.jpg", "crab-spider.jpg")) {
            assertThat(read("photos", name)).isEqualTo(name + " bytes");
        }
        assertThat(read("photos/tiles", "pipevine.jpg")).isEqualTo("pipevine.jpg tile");
        assertThat(root.resolve("photos/tiles/oak.jpg")).doesNotExist();
        assertThat(Files.list(root.resolve("photos/tiles")).map(Path::getFileName).map(Path::toString))
                .noneMatch(name -> name.startsWith("."));
        assertThat(report.filesCopied()).isEqualTo(7);
        assertThat(report.oldFiles()).hasSize(8).contains(root.resolve("insects/pipevine.jpg"),
                root.resolve("insects/tiles/pipevine.jpg"), root.resolve("plants/oak.jpg"));
    }

    @Test
    void aSecondRun_changesNothing() throws Exception {
        everyKindOfPhoto();
        PhotoMigration.migrate(connection, root);
        List<String> snapshot = schemas.snapshot();
        List<String> files = filesWithBytes();

        PhotoMigration.Report second = PhotoMigration.migrate(connection, root);

        assertThat(schemas.snapshot()).isEqualTo(snapshot);
        assertThat(filesWithBytes()).isEqualTo(files);
        assertThat(second.photosWritten()).isZero();
        assertThat(second.tablesFinalized()).isEmpty();
        assertThat(second.tablesAlreadyDone()).containsExactlyElementsOf(PhotoStoreSchemas.PHOTO_TABLES);
    }

    @Test
    void anInterruptedRun_isRerunToCompletion_reusingTheFilesItCopied() throws Exception {
        everyKindOfPhoto();
        Savepoint savepoint = connection.setSavepoint();
        PhotoMigration.migrate(connection, root);
        connection.rollback(savepoint);   // the database step never committed: the copied files are left behind
        List<String> copied = filesWithBytes();

        PhotoMigration.Report rerun = PhotoMigration.migrate(connection, root);

        assertThat(rerun.filesCopied()).isZero();
        assertThat(rerun.filesPresent()).isEqualTo(7);
        assertThat(filesWithBytes()).isEqualTo(copied);
        assertThat(schemas.strings("SELECT count(*) FROM photo")).containsExactly("7");
        assertTheSchemaFiles();
    }

    @Test
    void anExistingPhotoOfTheSameFile_isReused() throws Exception {
        everyKindOfPhoto();
        schemas.execute("INSERT INTO photo (id, owner_name, added_on, file_name, visibility)"
                + " VALUES ('019b2a00-0003-7000-8000-000000000003', NULL, now(), 'pipevine.jpg', 'PUBLIC')");

        PhotoMigration.Report report = PhotoMigration.migrate(connection, root);

        assertThat(schemas.strings("SELECT DISTINCT photo_id::text FROM insect_image WHERE parent_name = 'battus-philenor'"))
                .containsExactly("019b2a00-0003-7000-8000-000000000003");
        assertThat(report.photosReused()).isEqualTo(1);
        assertThat(report.photosWritten()).isEqualTo(6);
    }

    @Test
    void refusesAMissingFile_changingNothing() throws Exception {
        everyKindOfPhoto();
        Files.delete(root.resolve("plants/oak.jpg"));
        List<String> snapshot = schemas.snapshot();
        List<String> files = filesWithBytes();

        assertThatThrownBy(() -> PhotoMigration.migrate(connection, root))
                .hasMessageContaining("Refusing to move the photos")
                .hasMessageContaining("missing " + root.resolve("plants/oak.jpg"));
        assertThat(schemas.snapshot()).isEqualTo(snapshot);
        assertThat(filesWithBytes()).isEqualTo(files);
    }

    @Test
    void refusesAnotherFileOfTheSameNameInThePhotoStore_changingNothing() throws Exception {
        everyKindOfPhoto();
        file("photos", "beetle.jpg", "someone else's beetle");
        List<String> snapshot = schemas.snapshot();
        List<String> files = filesWithBytes();

        assertThatThrownBy(() -> PhotoMigration.migrate(connection, root))
                .hasMessageContaining("Refusing to move the photos")
                .hasMessageContaining("differs " + root.resolve("photos/beetle.jpg"));
        assertThat(schemas.snapshot()).isEqualTo(snapshot);
        assertThat(filesWithBytes()).isEqualTo(files);
    }

    @Test
    void refusesOneFileWantedByTwoOwners_changingNothing() throws Exception {
        everyKindOfPhoto();
        schemas.execute("UPDATE zone_photo SET resource_name = 'swallowtail.jpg' WHERE id = '" + POND_PHOTO + "'");
        file("zone", "swallowtail.jpg", "swallowtail.jpg bytes");
        List<String> snapshot = schemas.snapshot();

        assertThatThrownBy(() -> PhotoMigration.migrate(connection, root))
                .hasMessageContaining("Refusing to move the photos")
                .hasMessageContaining("swallowtail.jpg is named by rows wanting different owners or visibility");
        assertThat(schemas.snapshot()).isEqualTo(snapshot);
    }

    @Test
    void refusesAFileNameThatIsNotABaseName_changingNothing() throws Exception {
        everyKindOfPhoto();
        schemas.execute("UPDATE plant_image SET resource_name = '../photos/oak.jpg'");
        List<String> snapshot = schemas.snapshot();

        assertThatThrownBy(() -> PhotoMigration.migrate(connection, root))
                .hasMessageContaining("Refusing to move the photos")
                .hasMessageContaining("plant_image");
        assertThat(schemas.snapshot()).isEqualTo(snapshot);
        assertThat(root.resolve("photos")).doesNotExist();
    }

    @Test
    void refusesAMalformedOwner_listingItWithEveryOtherReason_changingNothing() throws Exception {
        everyKindOfPhoto();
        schemas.execute("UPDATE sighting SET observed_by = 'Not A Naturalist!'");
        Files.delete(root.resolve("plants/oak.jpg"));
        List<String> snapshot = schemas.snapshot();
        List<String> files = filesWithBytes();

        assertThatThrownBy(() -> PhotoMigration.migrate(connection, root))
                .hasMessageContaining("Refusing to move the photos")
                .hasMessageContaining("sighting_photo " + SIGHTING_PHOTO + ": 'swallowtail.jpg' (owner Not A Naturalist!)")
                .hasMessageContaining("missing " + root.resolve("plants/oak.jpg"));
        assertThat(schemas.snapshot()).isEqualTo(snapshot);
        assertThat(filesWithBytes()).isEqualTo(files);
    }

    @Test
    void aRun_removesThePartialCopiesAnInterruptedOneLeft() throws Exception {
        everyKindOfPhoto();
        file("photos/tiles", ".migrating-123.partial", "half a pond");

        PhotoMigration.migrate(connection, root);

        assertThat(root.resolve("photos/tiles/.migrating-123.partial")).doesNotExist();
        assertThat(read("photos", "pond.jpg")).isEqualTo("pond.jpg bytes");
    }

    @Test
    void refusesBeforeTheSqlScripts_changingNothing() throws Exception {
        everyKindOfPhotoWithoutTheScripts();
        List<String> snapshot = schemas.snapshot();

        assertThatThrownBy(() -> PhotoMigration.migrate(connection, root))
                .hasMessageContaining("Refusing to move the photos")
                .hasMessageContaining("2026-12-16");
        assertThat(schemas.snapshot()).isEqualTo(snapshot);
        assertThat(root.resolve("photos")).doesNotExist();
    }

    private void assertTheSchemaFiles() throws SQLException {
        schemas.createAfter();
        assertThat(schemas.columns(PhotoStoreSchemas.BEFORE)).isNotEmpty()
                .isEqualTo(schemas.columns(PhotoStoreSchemas.AFTER));
        assertThat(schemas.indexes(PhotoStoreSchemas.BEFORE)).isEqualTo(schemas.indexes(PhotoStoreSchemas.AFTER));
        assertThat(schemas.constraints(PhotoStoreSchemas.BEFORE)).isEqualTo(schemas.constraints(PhotoStoreSchemas.AFTER));
    }

    /**
     * Two zone photos (Backyard, shared with everyone; Delia's Pond, private), one sighting photo, two insect images
     * of one file (the pipevine) and one of another, a plant image without a tile and an arachnid image, each file in
     * its legacy space, then the three scripts.
     */
    private void everyKindOfPhoto() throws Exception {
        everyKindOfPhotoWithoutTheScripts();
        schemas.runTheScripts();
    }

    private void everyKindOfPhotoWithoutTheScripts() throws Exception {
        insertZones();
        insertZonePhoto(BACKYARD_PHOTO, "Backyard", "backyard.jpg");
        insertZonePhoto(POND_PHOTO, "Pond", "pond.jpg");
        schemas.execute("INSERT INTO sighting (id, observed_by, observed_on)"
                + " VALUES ('019b2b00-0000-7000-8000-000000000201', 'patrick-way', now())");
        schemas.execute("INSERT INTO sighting_photo (id, sighting_id, date_added, resource_name) VALUES ('"
                + SIGHTING_PHOTO + "', '019b2b00-0000-7000-8000-000000000201', TIMESTAMPTZ '2026-06-01 10:00Z',"
                + " 'swallowtail.jpg')");
        schemas.execute("INSERT INTO insect_image (id, parent_rank, parent_name, date_added, resource_name) VALUES"
                + " ('019b2b00-0000-7000-8000-000000000301', 'SPECIES', 'battus-philenor', now(), 'pipevine.jpg'),"
                + " ('019b2b00-0000-7000-8000-000000000302', 'GENUS', 'battus', now(), 'pipevine.jpg'),"
                + " ('019b2b00-0000-7000-8000-000000000303', 'ORDER', 'coleoptera', now(), 'beetle.jpg')");
        schemas.execute("INSERT INTO plant_image (id, parent_rank, parent_name, date_added, resource_name) VALUES"
                + " ('019b2b00-0000-7000-8000-000000000401', 'GENUS', 'quercus', now(), 'oak.jpg')");
        schemas.execute("INSERT INTO arachnid_image (id, parent_rank, parent_name, date_added, resource_name) VALUES"
                + " ('019b2b00-0000-7000-8000-000000000501', 'SPECIES', 'misumena-vatia', now(), 'crab-spider.jpg')");
        for (String[] spaceAndName : new String[][]{{"zone", "backyard.jpg"}, {"zone", "pond.jpg"},
                {"ecology", "swallowtail.jpg"}, {"insects", "pipevine.jpg"}, {"insects", "beetle.jpg"},
                {"plants", "oak.jpg"}, {"arachnids", "crab-spider.jpg"}}) {
            file(spaceAndName[0], spaceAndName[1], spaceAndName[1] + " bytes");
        }
        file("insects/tiles", "pipevine.jpg", "pipevine.jpg tile");
    }

    private void insertZones() throws SQLException {
        schemas.execute("INSERT INTO zone_info (zone_id, name, type, owner_name, sharing) VALUES"
                + " ('019b1beb-d900-7886-8348-4914a9e51501', 'Backyard', 'GARDEN', 'patrick-way', 'EVERYONE'),"
                + " ('019b1beb-d902-7000-8000-000000000001', 'Pond', 'POND', 'delia', 'PRIVATE')");
    }

    private void insertZonePhoto(String id, String zone, String file) throws SQLException {
        schemas.execute("INSERT INTO zone_photo (id, zone_id, taken_on, date_added, resource_name) SELECT '" + id
                + "', id, DATE '2026-05-01', now(), '" + file + "' FROM zone_info WHERE name = '" + zone + "'");
    }

    private void file(String directory, String name, String content) throws IOException {
        Path file = root.resolve(directory).resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    private String read(String directory, String name) throws IOException {
        return Files.readString(root.resolve(directory).resolve(name), StandardCharsets.UTF_8);
    }

    private List<Path> allFiles() throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(Files::isRegularFile).sorted().toList();
        }
    }

    private List<String> filesWithBytes() throws IOException {
        List<String> files = new ArrayList<>();
        for (Path file : allFiles()) {
            files.add(root.relativize(file) + " " + Files.readString(file, StandardCharsets.UTF_8));
        }
        return files;
    }
}
