-- One-off: add the table that records which of its sighting's participants a sighting photo shows (2026-12-14, sighting
-- photo tags). It creates sighting_photo_subject exactly as
-- domains/ecology/ecology-repository-rdbms/src/main/resources/schema/ecology.sql defines it (without its DROPs), so
-- db-init's drift check passes afterwards. Existing photos show nothing until they are tagged, so no rows are carried over.
--
-- Idempotent: CREATE TABLE IF NOT EXISTS, so it is safe to run twice and does nothing where the table exists. It touches
-- no other table. It is not applied automatically; run it by hand against the hosted database before deploying the build
-- that stores photo tags.

DO $tags$
BEGIN
    IF to_regclass('sighting_photo') IS NULL THEN
        RAISE EXCEPTION 'Refusing to add the sighting photo tags: sighting_photo does not exist. Nothing was changed.';
    END IF;

    CREATE TABLE IF NOT EXISTS sighting_photo_subject (
        photo_id       UUID         NOT NULL REFERENCES sighting_photo (id),   -- no cascade: tags go first
        ordinal        INTEGER      NOT NULL,                                  -- read back in order
        subject_domain VARCHAR(64)  NOT NULL,
        subject_rank   VARCHAR(32)  NOT NULL,
        subject_name   VARCHAR(128) NOT NULL,
        PRIMARY KEY (photo_id, ordinal),
        UNIQUE (photo_id, subject_domain, subject_rank, subject_name)
    );

    RAISE NOTICE 'sighting_photo_subject is in place';
END
$tags$;
