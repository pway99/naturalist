package com.naturalist.seeder;

import com.naturalist.data.FileName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.journal.JournalSettings;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.photos.Photo;
import com.naturalist.photos.PhotoId;
import com.naturalist.photos.PhotoSettings;
import com.naturalist.photos.Visibility;
import com.naturalist.zone.ZoneSettings;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Array;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * One-off (2026-12-16): moves every photo the journal, the zone galleries and the insects, plants and arachnids catalogue
 * images still keep as a file of their own into the one photo store, then finishes their schema. Run it after
 * {@code deploy/migrations/2026-12-16-photos.sql}, {@code 2026-12-16-journal-zone-photo-ids.sql} and
 * {@code 2026-12-16-organism-image-photo-ids.sql}, before the first start of the build that reads {@code photo_id}.
 * Runbook: {@code docs/runbooks/local-stack.md}, "Moving to the photo store (2026-12-16)".
 *
 * <p>A table those scripts left with rows still has {@code resource_name} (the file, in its legacy image space) and a
 * nullable {@code photo_id}. For each such row this copies {@code <root>/<space>/<resource_name>} (and its tile) to
 * {@code <root>/photos/<resource_name>}, writes the photo row and fills {@code photo_id}; then it drops
 * {@code resource_name} and sets {@code photo_id NOT NULL}, so the tables are exactly as the schema files declare them
 * and {@code db-init}'s drift check passes. A sighting photo is its observer's and private; a zone photo is the zone
 * owner's, public when the zone is shared with everyone and private otherwise; a catalogue image's photo has no owner
 * and is public. One file is one photo: rows naming the same file share it, and so does a photo row that already
 * names it with the same owner and visibility.
 *
 * <p>Nothing is changed until everything is checked: a missing file, another file of the same name already in the
 * photo store, one file wanted by two owners, a name that is not a plain file name, or a table the scripts have not
 * reached refuses the whole run, naming each reason. Each file is copied through a temporary file and an atomic move,
 * so it is either wholly there or not at all. A run first removes any such temporary file an interrupted run left behind (never a photo). The database writes and the schema change are one transaction, which the
 * caller commits: an interrupted run leaves the database as it was and some files already copied, and a rerun finds
 * those identical and reuses them. A run after a completed one finds no table to move and changes nothing.
 *
 * <p>The old files are never deleted: they stay where they were, and the report names every one, for Pat to remove
 * after checking the photos are served.
 *
 * <p>Connection settings are those of {@link DeploymentDbInitializer} ({@code naturalist.db.url},
 * {@code naturalist.db.username}, the {@code database-credential} file in {@code naturalist.secrets.directory}), and the
 * image store's root is {@code naturalist.images.root}, all required.
 */
public final class PhotoMigration {

    private static final Observer observer = Observer.forClass(PhotoMigration.class);

    private static final String PRIVATE = "'" + Visibility.PRIVATE.name() + "'";

    private static final String PUBLIC = "'" + Visibility.PUBLIC.name() + "'";

    /** Each table whose rows named a file of their own, the image space it is in, and how a row's owner and visibility are read. */
    private static final List<Source> SOURCES = List.of(
            new Source("sighting_photo", JournalSettings.IMAGE_SPACE,
                    "SELECT 'sighting_photo', t.id, t.resource_name, t.date_added, s.observed_by, " + PRIVATE
                            + " FROM sighting_photo t JOIN sighting s ON s.id = t.sighting_id WHERE t.photo_id IS NULL"),
            new Source("zone_photo", ZoneSettings.IMAGE_SPACE,
                    "SELECT 'zone_photo', t.id, t.resource_name, t.date_added, z.owner_name,"
                            + " CASE WHEN z.sharing = 'EVERYONE' THEN " + PUBLIC + " ELSE " + PRIVATE + " END"
                            + " FROM zone_photo t JOIN zone_info z ON z.id = t.zone_id WHERE t.photo_id IS NULL"),
            catalogue("insect_image", "insects"),
            catalogue("plant_image", "plants"),
            catalogue("arachnid_image", "arachnids"));

    private static final String TILES = "tiles";

    /** How a copy in progress is named, in the store's {@code tiles/}: swept at the start of every run. */
    private static final String TEMPORARY_PREFIX = ".migrating-";

    private static final String TEMPORARY_SUFFIX = ".partial";

    private PhotoMigration() {
    }

    public static void main(String[] args) throws SQLException {
        Path root = Path.of(DeploymentDbInitializer.requiredProperty("naturalist.images.root"));
        HikariConfig config = DeploymentDbInitializer.deploymentDatabase("naturalist-photo-migration");
        config.setMaximumPoolSize(1);
        try (HikariDataSource dataSource = new HikariDataSource(config); Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            Report report;
            try {
                report = migrate(connection, root);
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                observer.noticeError("main", "migrate", e, Handling.RETHROWN);
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    // the first failure is the one to report: the failed rollback rides along with it, never in its place
                    observer.noticeError("main", "rollback", rollbackFailure, Handling.SWALLOWED);
                    e.addSuppressed(rollbackFailure);
                }
                throw e;
            }
            print(report, root);
        }
    }

    /**
     * What one run did: the photo rows it wrote and the ones it reused, the references it filled, the files it copied
     * and the ones already in the photo store, the tables it finished and the ones already finished, every old file it
     * left in place (photos and tiles), and one line per photo moved.
     */
    record Report(int photosWritten, int photosReused, int referencesFilled, int filesCopied, int filesPresent,
                  List<String> tablesFinalized, List<String> tablesAlreadyDone, List<Path> oldFiles, List<String> moves) {
    }

    /**
     * Moves every pending photo under {@code imagesRoot} and finishes the schema, on {@code connection}'s current
     * transaction, which the caller commits (or rolls back on a throw). {@code connection} must not be in auto-commit
     * mode. Refuses, changing nothing, as the class comment says.
     */
    static Report migrate(Connection connection, Path imagesRoot) throws SQLException {
        MethodObserver methodObserver = observer.forMethod("migrate");
        methodObserver.arguments(i -> i
                .notNull(connection, "connection")
                .notNull(imagesRoot, "imagesRoot"))
                .throwWhenInvalid();

        Path store = imagesRoot.resolve(PhotoSettings.IMAGE_SPACE);
        sweepTemporaries(methodObserver, store.resolve(TILES));

        Map<String, Set<String>> columns = columns(connection);
        List<String> problems = new ArrayList<>();
        List<Source> pending = new ArrayList<>();
        List<String> alreadyDone = new ArrayList<>();
        if (!columns.containsKey("photo")) {
            problems.add("there is no photo table: run deploy/migrations/2026-12-16-photos.sql first");
        }
        for (Source source : SOURCES) {
            Set<String> held = columns.get(source.table());
            if (held == null) {
                problems.add("there is no " + source.table() + " table");
            } else if (held.contains("resource_name") && held.contains("photo_id")) {
                pending.add(source);
            } else if (held.contains("photo_id")) {
                alreadyDone.add(source.table());
            } else {
                problems.add(source.table() + " has no photo_id: run the 2026-12-16 photo-ids scripts in"
                        + " deploy/migrations first");
            }
        }
        refuseIfAny(methodObserver, problems);
        if (pending.isEmpty()) {
            return new Report(0, 0, 0, 0, 0, List.of(), alreadyDone, List.of(), List.of());
        }

        List<Row> rows = pendingRows(connection, pending);
        Map<String, List<Row>> byFile = rows.stream()
                .collect(Collectors.groupingBy(Row::fileName, TreeMap::new, Collectors.toList()));
        Map<String, List<ExistingPhoto>> existing = existingPhotos(connection, byFile.keySet());
        Predicate<Photo> validPhoto = methodObserver.validState(Level.WARN, (s, photo) -> s.namedEntity(photo, "photo"));

        List<Planned> plans = new ArrayList<>();
        for (Map.Entry<String, List<Row>> named : byFile.entrySet()) {
            Planned plan = plan(methodObserver, imagesRoot, store, named.getKey(), named.getValue(),
                    existing.getOrDefault(named.getKey(), List.of()), validPhoto, problems);
            if (plan != null) {
                plans.add(plan);
            }
        }
        refuseIfAny(methodObserver, problems);

        int copied = 0;
        int present = 0;
        List<Path> oldFiles = new ArrayList<>();
        for (Planned plan : plans) {
            // the tile first, so a photo in the store always has the tile it had (conform writes any it never had)
            copyTileIfMissing(methodObserver, plan, store);
            if (plan.copyFrom() != null) {
                copyAtomically(methodObserver, plan.copyFrom(), store.resolve(plan.fileName()), store.resolve(TILES));
                copied++;
            } else {
                present++;
            }
            oldFiles.addAll(plan.oldFiles());
        }

        int written = 0;
        int reused = 0;
        Map<String, List<Reference>> byTable = new LinkedHashMap<>();
        try (PreparedStatement insert = connection.prepareStatement(
                     "INSERT INTO photo (id, owner_name, added_on, file_name, visibility) VALUES (?, ?, ?, ?, ?)")) {
            for (Planned plan : plans) {
                if (plan.reused()) {
                    reused++;
                } else {
                    Photo photo = plan.photo();
                    insert.setObject(1, NamedValues.value(photo.id()));
                    insert.setString(2, photo.owner() == null ? null : NamedValues.value(photo.owner()));
                    insert.setTimestamp(3, Timestamp.from(photo.addedOn()));
                    insert.setString(4, plan.fileName());
                    insert.setString(5, photo.visibility().name());
                    insert.addBatch();
                    written++;
                }
                for (Row row : plan.rows()) {
                    byTable.computeIfAbsent(row.table(), table -> new ArrayList<>()).add(new Reference(row.id(), plan.photo().id()));
                }
            }
            insert.executeBatch();
        }
        int filled = 0;
        for (Map.Entry<String, List<Reference>> table : byTable.entrySet()) {
            try (PreparedStatement update = connection.prepareStatement(
                         "UPDATE " + table.getKey() + " SET photo_id = ? WHERE id = ?")) {
                for (Reference reference : table.getValue()) {
                    update.setObject(1, NamedValues.value(reference.photo()));
                    update.setObject(2, reference.row());
                    update.addBatch();
                    filled++;
                }
                update.executeBatch();
            }
        }

        List<String> unresolved = unresolvedReferences(connection, pending);
        if (!unresolved.isEmpty()) {
            methodObserver.refused("everyReferenceResolves").observe(Level.WARN);
            throw new IllegalStateException("Refusing to finish the photo tables: rows refer to no photo ("
                    + String.join(", ", unresolved) + "). The transaction is rolled back; the copied files stay.");
        }
        List<String> finalized = new ArrayList<>();
        try (Statement statement = connection.createStatement()) {
            for (Source source : pending) {
                statement.execute("ALTER TABLE " + source.table() + " DROP COLUMN resource_name");
                statement.execute("ALTER TABLE " + source.table() + " ALTER COLUMN photo_id SET NOT NULL");
                finalized.add(source.table());
            }
        }

        List<String> moves = plans.stream().map(plan -> plan.describe(imagesRoot)).toList();
        return new Report(written, reused, filled, copied, present, finalized, alreadyDone,
                oldFiles.stream().distinct().toList(), moves);
    }

    /**
     * The photo for one file name, from the rows naming it: refuses (adds to {@code problems} and answers null) a name or
     * owner that does not make a valid photo, rows wanting different owners or visibility, a photo row of that name
     * owned or seen otherwise, two legacy files of that name that differ, another file of that name already in the
     * photo store, and a file found nowhere.
     */
    private static @Nullable Planned plan(MethodObserver methodObserver, Path root, Path store, String name,
                                          List<Row> rows, List<ExistingPhoto> existing, Predicate<Photo> validPhoto,
                                          List<String> problems) {
        Set<Wanted> wanted = rows.stream().map(Row::wanted).collect(Collectors.toCollection(LinkedHashSet::new));
        Row first = rows.getFirst();
        Instant addedOn = rows.stream().map(Row::addedOn).min(Comparator.naturalOrder()).orElseThrow();
        String notAPhoto = first.table() + " " + first.id() + ": '" + name + "' (owner " + first.owner()
                + ") does not make a valid photo: a resource_name must be a plain file name and an owner a naturalist name";
        Photo photo;
        try {
            photo = new Photo(PhotoId.create(), first.owner() == null ? null : NaturalistName.of(first.owner()),
                    addedOn, FileName.of(name), first.visibility());
        } catch (RuntimeException e) {
            // a stored string a name type refuses to hold is one more reason to list, never a stop before the others
            methodObserver.noticeError("photoBuild", e, Handling.SWALLOWED);
            problems.add(notAPhoto + " (" + e.getMessage() + ")");
            return null;
        }
        if (!validPhoto.test(photo)) {
            problems.add(notAPhoto);
            return null;
        }
        if (wanted.size() > 1) {
            problems.add(name + " is named by rows wanting different owners or visibility: " + rows.stream()
                    .map(row -> row.table() + " " + row.id() + " " + row.wanted()).collect(Collectors.joining(", ")));
            return null;
        }
        boolean reused = false;
        if (existing.size() > 1) {
            problems.add(existing.size() + " photo rows already name " + name);
            return null;
        } else if (existing.size() == 1) {
            ExistingPhoto held = existing.getFirst();
            if (!held.wanted().equals(first.wanted())) {
                problems.add("photo " + held.id() + " already names " + name + " as " + held.wanted() + ", but "
                        + first.table() + " " + first.id() + " wants " + first.wanted());
                return null;
            }
            photo = new Photo(PhotoId.of(held.id()), photo.owner(), held.addedOn(), photo.file(), photo.visibility());
            reused = true;
        }

        List<Path> sources = rows.stream().map(Row::space).distinct().map(space -> root.resolve(space).resolve(name)).toList();
        List<Path> found = sources.stream().filter(Files::isRegularFile).toList();
        for (Path other : found.subList(Math.min(1, found.size()), found.size())) {
            if (!sameBytes(methodObserver, found.getFirst(), other)) {
                problems.add("the files " + found.getFirst() + " and " + other + " differ, and both are named " + name);
                return null;
            }
        }
        Path target = store.resolve(name);
        boolean inStore = Files.isRegularFile(target);
        if (inStore && !found.isEmpty() && !sameBytes(methodObserver, found.getFirst(), target)) {
            problems.add("differs " + target + ": another file of that name is already in the photo store, unlike "
                    + found.getFirst());
            return null;
        }
        if (!inStore && found.isEmpty()) {
            sources.forEach(source -> problems.add("missing " + source));
            return null;
        }
        List<Path> oldFiles = new ArrayList<>();
        for (Path source : found) {
            oldFiles.add(source);
            Path tile = source.getParent().resolve(TILES).resolve(name);
            if (Files.isRegularFile(tile)) {
                oldFiles.add(tile);
            }
        }
        Path tileSource = found.stream().map(source -> source.getParent().resolve(TILES).resolve(name))
                .filter(Files::isRegularFile).findFirst().orElse(null);
        return new Planned(name, photo, reused, rows, inStore ? null : found.getFirst(), tileSource, oldFiles);
    }

    private static void copyTileIfMissing(MethodObserver methodObserver, Planned plan, Path store) {
        Path tiles = store.resolve(TILES);
        if (plan.tileFrom() != null && !Files.exists(tiles.resolve(plan.fileName()))) {
            copyAtomically(methodObserver, plan.tileFrom(), tiles.resolve(plan.fileName()), tiles);
        }
    }

    /**
     * Deletes the temporary files an interrupted run left in {@code staging} (the store's {@code tiles/}): each is a
     * partial copy, never a photo or a tile, and the rerun copies that file again.
     */
    private static void sweepTemporaries(MethodObserver methodObserver, Path staging) {
        if (!Files.isDirectory(staging)) {
            return;
        }
        try (DirectoryStream<Path> temporaries = Files.newDirectoryStream(staging, TEMPORARY_PREFIX + "*" + TEMPORARY_SUFFIX)) {
            for (Path temporary : temporaries) {
                Files.deleteIfExists(temporary);
                System.out.println("removed a partial copy an interrupted run left: " + temporary);
            }
        } catch (IOException e) {
            methodObserver.noticeError("temporarySweep", e, Handling.WRAPPED);
            throw new UncheckedIOException("Failed removing the partial copies in " + staging
                    + ". Nothing was changed; remove the " + TEMPORARY_PREFIX + " files by hand and rerun.", e);
        }
    }

    /**
     * Copies {@code source} to {@code target} through a temporary file in {@code staging} (the store's {@code tiles/},
     * which {@code conform} never lists as photos) and an atomic move, so {@code target} is either whole or absent.
     */
    private static void copyAtomically(MethodObserver methodObserver, Path source, Path target, Path staging) {
        Path temporary = null;
        try {
            Files.createDirectories(staging);
            temporary = Files.createTempFile(staging, TEMPORARY_PREFIX, TEMPORARY_SUFFIX);
            Files.copy(source, temporary, StandardCopyOption.REPLACE_EXISTING);
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            methodObserver.noticeError("fileCopy", e, Handling.WRAPPED);
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException cleanup) {
                    methodObserver.noticeError("temporaryDelete", cleanup, Handling.SWALLOWED);
                    e.addSuppressed(cleanup);
                }
            }
            throw new UncheckedIOException("Failed copying " + source + " to " + target
                    + ". The database is unchanged; rerun after fixing the cause.", e);
        }
    }

    private static boolean sameBytes(MethodObserver methodObserver, Path one, Path other) {
        try {
            return Files.mismatch(one, other) == -1L;
        } catch (IOException e) {
            methodObserver.noticeError("fileCompare", e, Handling.WRAPPED);
            throw new UncheckedIOException("Failed comparing " + one + " with " + other, e);
        }
    }

    private static void refuseIfAny(MethodObserver methodObserver, List<String> problems) {
        if (!problems.isEmpty()) {
            methodObserver.refused("photosMovable").observe(Level.WARN);
            throw new IllegalStateException("Refusing to move the photos. Nothing was changed:\n  "
                    + String.join("\n  ", problems));
        }
    }

    /** The photo tables and {@code photo} that exist in the current schema, each with which of resource_name and photo_id it holds. */
    private static Map<String, Set<String>> columns(Connection connection) throws SQLException {
        List<String> tables = new ArrayList<>(SOURCES.stream().map(Source::table).toList());
        tables.add("photo");
        Map<String, Set<String>> columns = new HashMap<>();
        try (PreparedStatement select = connection.prepareStatement(
                     "SELECT t.table_name, c.column_name FROM information_schema.tables t"
                             + " LEFT JOIN information_schema.columns c ON c.table_schema = t.table_schema"
                             + " AND c.table_name = t.table_name AND c.column_name IN ('resource_name', 'photo_id')"
                             + " WHERE t.table_schema = current_schema() AND t.table_name = ANY (?)")) {
            select.setArray(1, connection.createArrayOf("varchar", tables.toArray()));
            try (ResultSet rows = select.executeQuery()) {
                while (rows.next()) {
                    Set<String> held = columns.computeIfAbsent(rows.getString(1), table -> new LinkedHashSet<>());
                    String column = rows.getString(2);
                    if (column != null) {
                        held.add(column);
                    }
                }
            }
        }
        return columns;
    }

    /** Every row of the pending tables that has no photo yet, in one read. */
    private static List<Row> pendingRows(Connection connection, List<Source> pending) throws SQLException {
        Map<String, String> spaces = pending.stream().collect(Collectors.toMap(Source::table, Source::space));
        String sql = pending.stream().map(Source::rows).collect(Collectors.joining(" UNION ALL "));
        List<Row> rows = new ArrayList<>();
        try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(sql)) {
            while (result.next()) {
                String table = result.getString(1);
                rows.add(new Row(table, spaces.get(table), result.getObject(2, UUID.class), result.getString(3),
                        result.getTimestamp(4).toInstant(), result.getString(5), Visibility.valueOf(result.getString(6))));
            }
        }
        return rows;
    }

    /** The photo rows that already name one of {@code fileNames}, by name, in one read. */
    private static Map<String, List<ExistingPhoto>> existingPhotos(Connection connection, Set<String> fileNames)
            throws SQLException {
        Map<String, List<ExistingPhoto>> existing = new HashMap<>();
        try (PreparedStatement select = connection.prepareStatement(
                     "SELECT id, owner_name, added_on, file_name, visibility FROM photo WHERE file_name = ANY (?)")) {
            Array names = connection.createArrayOf("varchar", fileNames.toArray());
            select.setArray(1, names);
            try (ResultSet rows = select.executeQuery()) {
                while (rows.next()) {
                    existing.computeIfAbsent(rows.getString("file_name"), name -> new ArrayList<>()).add(new ExistingPhoto(
                            rows.getObject("id", UUID.class), rows.getTimestamp("added_on").toInstant(),
                            new Wanted(rows.getString("owner_name"), Visibility.valueOf(rows.getString("visibility")))));
                }
            }
        }
        return existing;
    }

    /** Per pending table with any row lacking a photo, or naming one that does not exist: {@code table count}, in one read. */
    private static List<String> unresolvedReferences(Connection connection, List<Source> pending) throws SQLException {
        String sql = pending.stream().map(source -> "SELECT '" + source.table() + "', count(*) FROM " + source.table()
                + " t WHERE t.photo_id IS NULL OR NOT EXISTS (SELECT 1 FROM photo p WHERE p.id = t.photo_id)")
                .collect(Collectors.joining(" UNION ALL "));
        List<String> unresolved = new ArrayList<>();
        try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery(sql)) {
            while (rows.next()) {
                if (rows.getLong(2) > 0) {
                    unresolved.add(rows.getString(1) + " " + rows.getLong(2));
                }
            }
        }
        return unresolved;
    }

    private static void print(Report report, Path root) {
        if (report.tablesFinalized().isEmpty()) {
            System.out.println("Nothing to move: " + String.join(", ", report.tablesAlreadyDone())
                    + " already refer to the photo store. Nothing was changed.");
            return;
        }
        report.moves().forEach(System.out::println);
        report.oldFiles().forEach(file -> System.out.println("left in place: " + file));
        System.out.println("Photo migration committed: " + report.photosWritten() + " photos written, "
                + report.photosReused() + " reused, " + report.referencesFilled() + " references filled, "
                + report.filesCopied() + " files copied into " + root.resolve(PhotoSettings.IMAGE_SPACE) + ", "
                + report.filesPresent() + " already there. Finished: " + String.join(", ", report.tablesFinalized())
                + (report.tablesAlreadyDone().isEmpty() ? "" : "; already finished: "
                + String.join(", ", report.tablesAlreadyDone())) + ".");
        System.out.println("The " + report.oldFiles().size() + " old files (the 'left in place' lines) were not"
                + " deleted. Remove them once the photos are served from /photos.");
    }

    private static Source catalogue(String table, String space) {
        return new Source(table, space, "SELECT '" + table + "', t.id, t.resource_name, t.date_added, NULL, " + PUBLIC
                + " FROM " + table + " t WHERE t.photo_id IS NULL");
    }

    private record Source(String table, String space, String rows) {
    }

    /** Who a photo is for: its owner's name (null for a catalogue photo) and its visibility. */
    private record Wanted(@Nullable String owner, Visibility visibility) {

        @Override
        public String toString() {
            return (owner == null ? "no owner" : owner) + " " + visibility;
        }
    }

    private record Row(String table, String space, UUID id, String fileName, Instant addedOn, @Nullable String owner,
                       Visibility visibility) {

        Wanted wanted() {
            return new Wanted(owner, visibility);
        }
    }

    /** One row of a photo table ({@code row}, its id) and the photo it now refers to. */
    private record Reference(UUID row, PhotoId photo) {
    }

    private record ExistingPhoto(UUID id, Instant addedOn, Wanted wanted) {
    }

    private record Planned(String fileName, Photo photo, boolean reused, List<Row> rows, @Nullable Path copyFrom,
                           @Nullable Path tileFrom, List<Path> oldFiles) {

        String describe(Path root) {
            return (copyFrom == null ? "present " : "moved " + root.relativize(copyFrom) + " -> ")
                    + PhotoSettings.IMAGE_SPACE + "/" + fileName + " (photo " + NamedValues.value(photo.id()) + ", "
                    + new Wanted(photo.owner() == null ? null : NamedValues.value(photo.owner()), photo.visibility())
                    + (reused ? ", reused" : "") + ", " + rows.size() + " reference" + (rows.size() == 1 ? "" : "s") + ")";
        }
    }
}
