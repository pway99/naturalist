-- One-off: the insects, plants and arachnids catalogue images refer to the one photo store (2026-12-16).
--
-- An insect_image, plant_image or arachnid_image row no longer names a file of its own (resource_name, in the insects,
-- plants and arachnids image spaces): each holds photo_id, the UUID of its photo in the photos domain's photo table (a
-- soft cross-domain reference, no FK), as insects.sql, plants.sql and arachnids.sql define it. Run 2026-12-16-photos.sql
-- first.
--
-- It changes the schema only and moves no file. Each table is handled on its own:
--   * empty: resource_name is dropped and photo_id UUID NOT NULL added, exactly as the schema files define it, so
--     db-init's drift check passes afterwards;
--   * with rows: photo_id UUID is added, nullable, and resource_name is kept, so no row loses the file it names. The
--     photo migration (the PhotoMigration main, Task 17 of the identify-while-adding-a-sighting plan) moves each file
--     into the photos space, writes its photo row (no owner, public: a catalogue photo), fills photo_id, then drops
--     resource_name and sets photo_id NOT NULL. Until it has run, the drift check reports that table, and the build
--     that reads photo_id must not be deployed.
--
-- It refuses (RAISE EXCEPTION, nothing changed) when any of the three tables is missing, has no resource_name or
-- already has a photo_id. It is one DO block, so it is one statement and one transaction: it either changes all three
-- tables or changes nothing, with or without psql's --single-transaction. It touches no other table. It is not applied
-- automatically; run it by hand against the hosted database.

DO $photo_ids$
DECLARE
    tbl      TEXT;
    has_rows BOOLEAN;
BEGIN
    FOREACH tbl IN ARRAY ARRAY['insect_image', 'plant_image', 'arachnid_image'] LOOP
        IF to_regclass(tbl) IS NULL THEN
            RAISE EXCEPTION 'Refusing to change %: the table does not exist. Nothing was changed.', tbl;
        END IF;
        IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                       WHERE table_schema = current_schema() AND table_name = tbl
                         AND column_name = 'resource_name') THEN
            RAISE EXCEPTION 'Refusing to change %: it has no resource_name column. Nothing was changed.', tbl;
        END IF;
        IF EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = current_schema() AND table_name = tbl
                     AND column_name = 'photo_id') THEN
            RAISE EXCEPTION 'Refusing to change %: it already has a photo_id column. Nothing was changed.', tbl;
        END IF;
    END LOOP;

    FOREACH tbl IN ARRAY ARRAY['insect_image', 'plant_image', 'arachnid_image'] LOOP
        EXECUTE format('SELECT EXISTS (SELECT 1 FROM %I)', tbl) INTO has_rows;
        EXECUTE format('ALTER TABLE %I ADD COLUMN photo_id UUID', tbl);
        IF has_rows THEN
            RAISE NOTICE '% has rows: photo_id added, nullable, and resource_name kept for the photo migration', tbl;
        ELSE
            EXECUTE format('ALTER TABLE %I DROP COLUMN resource_name', tbl);
            EXECUTE format('ALTER TABLE %I ALTER COLUMN photo_id SET NOT NULL', tbl);
            RAISE NOTICE '% was empty: resource_name dropped, photo_id UUID NOT NULL added', tbl;
        END IF;
    END LOOP;
END
$photo_ids$;
