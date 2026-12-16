-- One-off: add the photos table to a database db-init built before it (2026-12-16, one photo store).
--
-- It creates the table photo, empty, exactly as domains/photos/photos-repository-rdbms/src/main/resources/schema/photos.sql
-- defines it (without its DROP), so db-init's drift check passes afterwards. It moves no existing photo: the journal's,
-- the zones' and the organism pages' files are moved into it by a later migration.
--
-- It refuses (RAISE EXCEPTION, nothing changed) when the table already exists. It is one DO block, so it is one
-- statement and one transaction: it either adds the table or changes nothing, with or without psql's
-- --single-transaction. It touches no other table. It is not applied automatically; run it by hand against the hosted
-- database before deploying the build that composes the photos domain.

DO $photos$
BEGIN
    IF to_regclass('photo') IS NOT NULL THEN
        RAISE EXCEPTION 'Refusing to add the photos table: photo already exists. Nothing was changed.';
    END IF;

    CREATE TABLE photo (
        id         UUID         PRIMARY KEY,
        owner_name VARCHAR(64),                    -- nullable soft ref to the naturalist's name, no FK
        added_on   TIMESTAMPTZ  NOT NULL,
        file_name  VARCHAR(255) NOT NULL,
        visibility VARCHAR(16)  NOT NULL,
        CONSTRAINT photo_owned_or_public CHECK (owner_name IS NOT NULL OR visibility = 'PUBLIC')
    );

    RAISE NOTICE 'added the photos table';
END
$photos$;
