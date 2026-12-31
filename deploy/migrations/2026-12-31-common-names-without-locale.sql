-- One-off: a common name is only its text (2026-12-31). Every name was recorded in English, and no page showed the
-- language.
--
-- What changes: each of the sixteen *_common_name tables loses its locale column, and its primary key becomes the owner
-- and the label, as the schema files now have them.
--
-- It refuses, changing nothing, when any name is not in English: dropping its language would lose something. Running it
-- again changes nothing.
--
-- Stop the app first, and start the new version after it: the old version reads and writes the column, and the new
-- version does not.
--
-- It is one DO block, so it is one statement and one transaction. It is not applied automatically; run it by hand
-- against a database initialized before 2026-12-31. New deployments get the tables from the schema files.

DO $migration$
DECLARE
    domain_name TEXT;
    rank_name   TEXT;
    names       TEXT;
    others      BIGINT;
BEGIN
    FOREACH domain_name IN ARRAY ARRAY ['insect', 'plant', 'arachnid', 'vertebrate'] LOOP
        FOREACH rank_name IN ARRAY ARRAY ['order', 'family', 'genus', 'species'] LOOP
            names := domain_name || '_' || rank_name || '_common_name';
            IF EXISTS (SELECT 1 FROM pg_attribute
                       WHERE attrelid = names::regclass AND attname = 'locale' AND NOT attisdropped) THEN
                EXECUTE format('SELECT count(*) FROM %I WHERE locale <> ''en''', names) INTO others;
                IF others > 0 THEN
                    RAISE EXCEPTION 'Refusing to drop the locale of common names: % holds % not in English', names, others;
                END IF;
                -- The primary key holds the column, so it goes with it.
                EXECUTE format('ALTER TABLE %I DROP COLUMN locale', names);
                EXECUTE format('ALTER TABLE %I ADD PRIMARY KEY (%I, label)', names, rank_name || '_id');
            END IF;
        END LOOP;
    END LOOP;
END
$migration$;
