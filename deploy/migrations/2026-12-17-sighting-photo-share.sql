-- One-off: a sighting photo carries its share status (2026-12-17).
--
-- A journal photo may be submitted for review, to appear on the public page of one organism it shows; a reviewer shares
-- it or returns it with a note. The share is stored flat on the sighting_photo row, in seven nullable columns, as
-- ecology.sql defines them: share_subject_domain, share_subject_rank, share_subject_name, share_status,
-- share_submitted_on, share_reviewed_on and share_note. All seven are null while a photo is private, so every existing
-- row stays private and no row is changed. It also adds the review queue's index, sighting_photo_share_status_idx on
-- (share_status, share_submitted_on), as ecology.sql defines it. Run 2026-12-16-journal-zone-photo-ids.sql (and the
-- photo migration) first.
--
-- It refuses (RAISE EXCEPTION, nothing changed) when sighting_photo is missing or already has any share_ column. It is
-- one DO block, so it is one statement and one transaction: it either adds all seven columns and the index or changes
-- nothing, with or without psql's --single-transaction. It touches no other table. It is not applied automatically; run
-- it by hand against the hosted database.

DO $share$
BEGIN
    IF to_regclass('sighting_photo') IS NULL THEN
        RAISE EXCEPTION 'Refusing to change sighting_photo: the table does not exist. Nothing was changed.';
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_schema = current_schema() AND table_name = 'sighting_photo'
                 AND column_name LIKE 'share\_%') THEN
        RAISE EXCEPTION 'Refusing to change sighting_photo: it already has a share column. Nothing was changed.';
    END IF;

    ALTER TABLE sighting_photo
        ADD COLUMN share_subject_domain VARCHAR(64),
        ADD COLUMN share_subject_rank   VARCHAR(32),
        ADD COLUMN share_subject_name   VARCHAR(128),
        ADD COLUMN share_status         VARCHAR(16),
        ADD COLUMN share_submitted_on   TIMESTAMPTZ,
        ADD COLUMN share_reviewed_on    TIMESTAMPTZ,
        ADD COLUMN share_note           TEXT;
    CREATE INDEX sighting_photo_share_status_idx ON sighting_photo (share_status, share_submitted_on);
    RAISE NOTICE 'sighting_photo: the seven share columns and the share status index added, null on every row (every photo stays private)';
END
$share$;
